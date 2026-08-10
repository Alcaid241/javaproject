"""文件职责：提供银行年报解析服务的 HTTP/MCP 入口与请求校验。"""

from __future__ import annotations

import argparse
import json
import logging
import os
import threading
import uuid
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any, Callable
from urllib.parse import unquote, urlparse

from .extractor import extract_metrics


TOOL_NAME = "annual_report.extract_metrics"
MAX_REQUEST_BYTES = 1_048_576
LOG = logging.getLogger("annual-report-parser")


class ToolInputError(ValueError):
    pass


def default_allowed_roots() -> tuple[Path, ...]:
    configured = os.getenv("ANNUAL_REPORT_ALLOWED_ROOTS", "")
    if configured:
        return tuple(Path(value).resolve() for value in configured.split(os.pathsep) if value.strip())
    return ((Path(__file__).resolve().parents[3] / "data" / "knowledge").resolve(),)


def resolve_file_uri(value: Any, allowed_roots: tuple[Path, ...]) -> Path:
    uri = str(value or "").strip()
    parsed = urlparse(uri)
    if parsed.scheme != "file":
        raise ToolInputError("fileUri must use the file scheme; upload binary content is not accepted")
    raw_path = unquote(parsed.path)
    if os.name == "nt" and re_drive_path(raw_path):
        raw_path = raw_path[1:]
    path = Path(raw_path).resolve()
    if not path.is_file() or path.suffix.lower() != ".pdf":
        raise ToolInputError("fileUri must reference an existing PDF")
    if not any(path == root or root in path.parents for root in allowed_roots):
        raise ToolInputError("fileUri is outside the configured annual-report roots")
    return path


def re_drive_path(value: str) -> bool:
    return len(value) >= 3 and value[0] == "/" and value[1].isalpha() and value[2] == ":"


def execute_tool(request: dict[str, Any], allowed_roots: tuple[Path, ...]) -> dict[str, Any]:
    arguments = request.get("arguments")
    if not isinstance(arguments, dict):
        raise ToolInputError("arguments object is required")
    document_id = str(arguments.get("documentId") or "")
    try:
        uuid.UUID(document_id)
    except ValueError as error:
        raise ToolInputError("documentId must be a UUID") from error
    pdf_path = resolve_file_uri(arguments.get("fileUri"), allowed_roots)
    return extract_metrics(
        pdf_path=pdf_path,
        metric_catalog=arguments.get("metricCatalog"),
        requested_codes=arguments.get("metricCodes") or (),
        sections=arguments.get("sections") or ("1.3", "1.4", "1.5"),
        scan_mode=str(arguments.get("scanMode") or "auto"),
        context_lines=int(arguments.get("contextLines") or 1),
        ocr_enabled=bool(arguments.get("ocrEnabled", True)),
    )


def create_handler(allowed_roots: tuple[Path, ...], max_concurrency: int = 2,
                   executor: Callable[[dict[str, Any], tuple[Path, ...]], dict[str, Any]] = execute_tool):
    semaphore = threading.BoundedSemaphore(max(1, min(max_concurrency, 16)))
    bearer_token = os.getenv("ANNUAL_REPORT_MCP_TOKEN", "").strip()

    class Handler(BaseHTTPRequestHandler):
        server_version = "AnnualReportMcp/1.0"

        def do_GET(self) -> None:
            if self.path == "/health":
                self._json(HTTPStatus.OK, {"status": "UP", "tool": TOOL_NAME})
                return
            if self.path in {"/mcp/tools", "/mcp/tools/list"}:
                self._json(HTTPStatus.OK, {"tools": [{
                    "name": TOOL_NAME,
                    "description": "Extract page-level metric evidence from Chinese bank annual reports",
                }]})
                return
            self._json(HTTPStatus.NOT_FOUND, {"error": "not found"})

        def do_POST(self) -> None:
            if self.path != f"/mcp/tools/{TOOL_NAME}":
                self._json(HTTPStatus.NOT_FOUND, {"error": "unknown tool"})
                return
            if bearer_token and self.headers.get("Authorization") != f"Bearer {bearer_token}":
                self._json(HTTPStatus.UNAUTHORIZED, {"error": "unauthorized"})
                return
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if length <= 0 or length > MAX_REQUEST_BYTES:
                    raise ToolInputError("request body size is invalid")
                request = json.loads(self.rfile.read(length).decode("utf-8"))
                if not isinstance(request, dict):
                    raise ToolInputError("request body must be a JSON object")
                if not semaphore.acquire(timeout=1):
                    self._tool_result(False, error="parser is busy; retry later")
                    return
                try:
                    payload = executor(request, allowed_roots)
                finally:
                    semaphore.release()
                self._tool_result(True, content=json.dumps(payload, ensure_ascii=False))
            except (ToolInputError, ValueError, json.JSONDecodeError) as error:
                self._tool_result(False, error=str(error))
            except Exception as error:
                LOG.exception("annual-report extraction failed")
                self._tool_result(False, error=f"parser failure: {error}")

        def _tool_result(self, success: bool, content: str | None = None,
                         error: str | None = None) -> None:
            self._json(HTTPStatus.OK, {
                "toolName": TOOL_NAME,
                "result": {"toolName": TOOL_NAME, "success": success,
                           "content": content, "error": error},
            })

        def _json(self, status: HTTPStatus, value: dict[str, Any]) -> None:
            body = json.dumps(value, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, pattern: str, *args: Any) -> None:
            LOG.info("%s - %s", self.address_string(), pattern % args)

    return Handler


def build_server(host: str, port: int, allowed_roots: tuple[Path, ...] | None = None,
                 max_concurrency: int | None = None,
                 executor: Callable[[dict[str, Any], tuple[Path, ...]], dict[str, Any]] = execute_tool):
    roots = allowed_roots or default_allowed_roots()
    concurrency = max_concurrency or int(os.getenv("ANNUAL_REPORT_MAX_CONCURRENCY", "2"))
    return ThreadingHTTPServer((host, port), create_handler(roots, concurrency, executor))


def main() -> None:
    parser = argparse.ArgumentParser(description="Bank annual-report MCP HTTP service")
    parser.add_argument("--host", default=os.getenv("ANNUAL_REPORT_HOST", "127.0.0.1"))
    parser.add_argument("--port", type=int, default=int(os.getenv("ANNUAL_REPORT_PORT", "8088")))
    args = parser.parse_args()
    logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"),
                        format="%(asctime)s %(levelname)s %(name)s %(message)s")
    server = build_server(args.host, args.port)
    LOG.info("serving %s on http://%s:%s; allowedRoots=%s", TOOL_NAME, args.host, args.port,
             [str(root) for root in default_allowed_roots()])
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()

