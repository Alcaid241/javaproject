import json
import tempfile
import threading
import unittest
import urllib.request
import uuid
from pathlib import Path

from annual_report_parser.server import TOOL_NAME, build_server, resolve_file_uri


class ServerContractTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name).resolve()
        self.pdf = self.root / "report.pdf"
        self.pdf.write_bytes(b"pdf-placeholder")

        def stub(request, allowed_roots):
            resolved = resolve_file_uri(request["arguments"]["fileUri"], allowed_roots)
            self.assertEqual(self.pdf, resolved)
            return {"status": "COMPLETED", "routing": {"method": "bookmarks"},
                    "records": [], "coverage": {"pagesScanned": 1, "pagesHit": 0}}

        self.server = build_server("127.0.0.1", 0, (self.root,), 1, stub)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.base = f"http://127.0.0.1:{self.server.server_port}"

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)
        self.temp.cleanup()

    def test_health_and_tool_discovery(self):
        health = json.load(urllib.request.urlopen(self.base + "/health"))
        tools = json.load(urllib.request.urlopen(self.base + "/mcp/tools"))
        self.assertEqual("UP", health["status"])
        self.assertEqual(TOOL_NAME, tools["tools"][0]["name"])

    def test_java_compatible_tool_envelope(self):
        body = json.dumps({"arguments": {
            "documentId": str(uuid.uuid4()),
            "fileUri": self.pdf.as_uri(),
            "metricCatalog": [{"code": "REV", "name": "营业收入", "aliases": []}],
        }}).encode()
        request = urllib.request.Request(self.base + f"/mcp/tools/{TOOL_NAME}", data=body,
                                         headers={"Content-Type": "application/json"})
        response = json.load(urllib.request.urlopen(request))
        self.assertTrue(response["result"]["success"])
        payload = json.loads(response["result"]["content"])
        self.assertEqual("COMPLETED", payload["status"])

    def test_rejects_file_outside_allowed_root(self):
        body = json.dumps({"arguments": {
            "documentId": str(uuid.uuid4()),
            "fileUri": Path(__file__).resolve().as_uri(),
            "metricCatalog": [{"code": "REV", "name": "营业收入", "aliases": []}],
        }}).encode()
        request = urllib.request.Request(self.base + f"/mcp/tools/{TOOL_NAME}", data=body,
                                         headers={"Content-Type": "application/json"})
        response = json.load(urllib.request.urlopen(request))
        self.assertFalse(response["result"]["success"])


if __name__ == "__main__":
    unittest.main()
