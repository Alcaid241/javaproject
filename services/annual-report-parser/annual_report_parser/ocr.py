"""文件职责：为扫描型 PDF 提供 OCR 识别和文本恢复能力。"""

from __future__ import annotations

import os
import shutil
import subprocess
import tempfile
from pathlib import Path
from typing import Iterable


class OcrUnavailableError(RuntimeError):
    pass


def _command(env_name: str, fallback: str) -> str:
    configured = os.getenv(env_name, "").strip()
    executable = configured or shutil.which(fallback)
    if not executable:
        raise OcrUnavailableError(f"OCR dependency is unavailable: {env_name} or {fallback}")
    return executable


def ocr_pdf_pages(pdf_path: Path, page_indexes: Iterable[int]) -> dict[int, str]:
    """Render selected PDF pages and OCR them without invoking a shell."""
    pdftoppm = _command("PDFTOPPM_COMMAND", "pdftoppm")
    tesseract = _command("TESSERACT_COMMAND", "tesseract")
    language = os.getenv("OCR_LANGUAGE", "chi_sim+eng")
    dpi = max(150, min(int(os.getenv("OCR_DPI", "300")), 600))
    timeout = max(10, min(int(os.getenv("OCR_PAGE_TIMEOUT_SECONDS", "90")), 600))
    pages = sorted(set(int(index) for index in page_indexes if int(index) >= 0))
    maximum = max(1, min(int(os.getenv("OCR_MAX_PAGES", "500")), 2000))
    if len(pages) > maximum:
        raise ValueError(f"OCR page count exceeds safety limit: {len(pages)} > {maximum}")

    results: dict[int, str] = {}
    with tempfile.TemporaryDirectory(prefix="annual-report-ocr-") as directory:
        root = Path(directory)
        for page_index in pages:
            prefix = root / f"page-{page_index + 1}"
            render = subprocess.run([
                pdftoppm, "-f", str(page_index + 1), "-l", str(page_index + 1),
                "-r", str(dpi), "-png", "-singlefile", str(pdf_path), str(prefix),
            ], capture_output=True, text=True, timeout=timeout, check=False)
            image = prefix.with_suffix(".png")
            if render.returncode != 0 or not image.is_file():
                raise RuntimeError(f"PDF page rendering failed at page {page_index + 1}: {render.stderr.strip()}")
            recognition = subprocess.run([
                tesseract, str(image), "stdout", "-l", language, "--psm", "6",
            ], capture_output=True, text=True, encoding="utf-8", errors="replace",
                timeout=timeout, check=False)
            if recognition.returncode != 0:
                raise RuntimeError(f"OCR failed at page {page_index + 1}: {recognition.stderr.strip()}")
            results[page_index] = recognition.stdout.strip()
    return results

