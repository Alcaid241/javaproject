"""文件职责：负责从银行年报 PDF 中提取页面文本、章节和结构化内容。"""

from __future__ import annotations

import re
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Iterable

from pypdf import PdfReader

from .ocr import OcrUnavailableError, ocr_pdf_pages


NUMBER_RE = re.compile(
    r"(?<![A-Za-z])[-+]?\d[\d,]*(?:\.\d+)?\s*"
    r"(?:%|％|个百分点|个基点|亿元|百万元|万元|千元|元|万户|万名|万人|亿户|户|人|个|项|次|家|倍|元/股)?"
)
NUMBER_TOKEN_RE = re.compile(
    r"(?<![A-Za-z])(?P<number>[-+]?\d[\d,]*(?:\.\d+)?)\s*"
    r"(?P<unit>%|％|个百分点|个基点|亿元|百万元|万元|千元|元/股|元|万户|万名|万人|亿户|户|人|个|项|次|家|倍)?"
)
UNIT_HEADER_RE = re.compile(
    r"(?:单位|币种)\s*[：:]?\s*(人民币)?\s*(亿元|百万元|万元|千元|元/股|元|%|％|万户|户|万人|人)"
)
YEAR_RE = re.compile(r"(?<!\d)(20\d{2})(?:年|年度)?(?!\d)")
NOISE_TERMS = ("荣誉与奖项", "获奖名单", "评选活动", "金融科技创新大赛")
TARGET_CHAPTERS = {
    "accounting": ("会计数据和财务指标", "主要会计数据和财务指标", "财务摘要"),
    "mda": ("管理层讨论与分析", "经营情况讨论与分析", "董事会报告", "经营管理情况分析"),
}
CHAPTER_LINE_RE = re.compile(
    r"^(第[一二三四五六七八九十百0-9]+章)\s*(.+?)\s*[.·… ]{2,}\s*(\d+)\s*$"
)


@dataclass(frozen=True)
class MetricSpec:
    code: str
    name: str
    aliases: tuple[str, ...]
    unit: str = ""
    scope: str = ""
    value_type: str = ""
    allowed_units: tuple[str, ...] = ()


def clean(text: str | None) -> str:
    return re.sub(r"[ \t\u3000]+", " ", text or "").strip()


def parse_catalog(raw: Any, requested_codes: Iterable[str] = ()) -> list[MetricSpec]:
    if not isinstance(raw, list) or not raw:
        raise ValueError("metricCatalog must be a non-empty array supplied by the Java metric dictionary")
    requested = {str(code).strip() for code in requested_codes if str(code).strip()}
    if len(raw) > 500:
        raise ValueError("metricCatalog exceeds the 500-item safety limit")
    result: list[MetricSpec] = []
    seen: set[str] = set()
    for item in raw:
        if not isinstance(item, dict):
            continue
        code = str(item.get("code", "")).strip()
        name = str(item.get("name", "")).strip()
        aliases = tuple(dict.fromkeys(
            value.strip() for value in [name, *map(str, item.get("aliases") or [])] if value.strip()
        ))
        if not code or not name or not aliases or code in seen:
            continue
        if requested and code not in requested:
            continue
        seen.add(code)
        result.append(MetricSpec(
            code,
            name,
            aliases,
            str(item.get("unit") or ""),
            str(item.get("scope") or ""),
            str(item.get("valueType") or _value_type(str(item.get("unit") or ""))),
            tuple(str(value).strip() for value in item.get("allowedUnits") or ()
                  if str(value).strip()),
        ))
    if requested - seen:
        raise ValueError(f"metricCatalog is missing requested codes: {sorted(requested - seen)}")
    if not result:
        raise ValueError("metricCatalog contains no usable metric definitions")
    return result


def _matches_target(title: str, aliases: Iterable[str]) -> bool:
    compact = re.sub(r"\s+", "", title or "")
    return any(alias in compact for alias in aliases)


def _top_level_bookmarks(reader: PdfReader) -> list[tuple[str, int]]:
    try:
        outline = reader.outline
    except Exception:
        return []
    items: list[tuple[str, int]] = []
    for node in outline:
        if isinstance(node, list):
            continue
        title = getattr(node, "title", "")
        try:
            page = reader.get_destination_page_number(node)
        except Exception:
            continue
        if page >= 0:
            items.append((title, page))
    return sorted(set(items), key=lambda item: item[1])


def _ranges_from_bookmarks(reader: PdfReader) -> dict[str, tuple[int, int, str]]:
    bookmarks = _top_level_bookmarks(reader)
    found: dict[str, tuple[int, int, str]] = {}
    for index, (title, start) in enumerate(bookmarks):
        for key, aliases in TARGET_CHAPTERS.items():
            if _matches_target(title, aliases):
                end = bookmarks[index + 1][1] - 1 if index + 1 < len(bookmarks) else len(reader.pages) - 1
                found[key] = (start, max(start, end), title)
    return found if set(found) == set(TARGET_CHAPTERS) else {}


def _printed_toc_entries(reader: PdfReader, scan_pages: int = 20) -> list[tuple[str, int]]:
    entries: list[tuple[str, int]] = []
    for page_index in range(min(scan_pages, len(reader.pages))):
        text = reader.pages[page_index].extract_text() or ""
        for raw in text.splitlines():
            match = CHAPTER_LINE_RE.match(clean(raw))
            if match:
                entries.append((match.group(2), int(match.group(3))))
    return entries


def _locate_heading_near(reader: PdfReader, title: str, printed_page: int,
                         max_offset: int = 20) -> int | None:
    aliases = next((values for values in TARGET_CHAPTERS.values()
                    if _matches_target(title, values)), (title,))
    for offset in range(-3, max_offset + 1):
        index = printed_page - 1 + offset
        if 0 <= index < len(reader.pages):
            head = re.sub(r"\s+", "", (reader.pages[index].extract_text() or "")[:1200])
            if any(alias in head for alias in aliases):
                return index
    return None


def _ranges_from_printed_toc(reader: PdfReader) -> dict[str, tuple[int, int, str]]:
    located: list[tuple[str, int]] = []
    for title, printed_page in _printed_toc_entries(reader):
        actual = _locate_heading_near(reader, title, printed_page)
        if actual is not None:
            located.append((title, actual))
    located = sorted(set(located), key=lambda item: item[1])
    found: dict[str, tuple[int, int, str]] = {}
    for index, (title, start) in enumerate(located):
        for key, aliases in TARGET_CHAPTERS.items():
            if _matches_target(title, aliases):
                end = located[index + 1][1] - 1 if index + 1 < len(located) else len(reader.pages) - 1
                found[key] = (start, max(start, end), title)
    return found if set(found) == set(TARGET_CHAPTERS) else {}


def discover_page_ranges(reader: PdfReader, scan_mode: str) -> tuple[list[tuple[int, int, str]], str]:
    if scan_mode == "full":
        return [(0, len(reader.pages) - 1, "完整文档")], "full"
    found = _ranges_from_bookmarks(reader)
    method = "bookmarks"
    if not found:
        found = _ranges_from_printed_toc(reader)
        method = "printed_toc"
    if found:
        return sorted(found.values(), key=lambda item: item[0]), method
    if scan_mode == "chapters":
        raise ValueError("could not reliably locate both target chapters from bookmarks or table of contents")
    return [(0, len(reader.pages) - 1, "完整文档")], "full_fallback"


def _evidence_window(lines: list[str], index: int, radius: int) -> str:
    start = max(0, index - radius)
    end = min(len(lines), index + radius + 1)
    return " ".join(value for value in lines[start:end] if value)


def _value_type(unit: str) -> str:
    normalized = (unit or "").replace("％", "%")
    if normalized == "%":
        return "PERCENTAGE"
    if normalized == "元/股":
        return "PER_SHARE"
    if normalized.endswith("元"):
        return "AMOUNT"
    if normalized.endswith("户"):
        return "COUNT_ACCOUNT"
    if normalized.endswith("人") or normalized.endswith("名"):
        return "COUNT_PERSON"
    return "NUMBER"


def _alias_matches(line: str, specs: list[MetricSpec]) -> list[tuple[MetricSpec, str, int, int]]:
    """Find the most specific metric aliases without duplicating contained generic aliases."""
    lowered = line.lower()
    matches: list[tuple[MetricSpec, str, int, int]] = []
    for spec in specs:
        candidates: list[tuple[str, int, int]] = []
        for alias in spec.aliases:
            pattern = re.compile(r"\s*".join(re.escape(char) for char in alias), re.IGNORECASE)
            match = pattern.search(line)
            if match:
                candidates.append((alias, match.start(), match.end()))
        if candidates:
            alias, start, end = max(candidates, key=lambda item: (len(item[0]), -item[1]))
            matches.append((spec, alias, start, end))
    result: list[tuple[MetricSpec, str, int, int]] = []
    for candidate in matches:
        _, alias, start, end = candidate
        contained = any(
            other is not candidate
            and other[2] <= start
            and end <= other[3]
            and len(other[1]) > len(alias)
            for other in matches
        )
        if not contained:
            result.append(candidate)
    return result


def _declared_unit(lines: list[str], line_index: int) -> str:
    """Inherit a table unit only from the current line or nearby preceding table headers."""
    for index in range(line_index, max(-1, line_index - 30), -1):
        match = UNIT_HEADER_RE.search(lines[index])
        if match:
            return match.group(2).replace("％", "%")
    return ""


def _bound_value(line: str, keyword_end: int, following_line: str,
                 declared_unit: str) -> tuple[str, str, str]:
    """Bind only a same-line value or a numeric continuation on the immediately following line."""
    same_line = NUMBER_TOKEN_RE.search(line[keyword_end:])
    continuation = None
    if not same_line and following_line:
        continuation = re.match(
            r"^(?:金额|数值|本期|报告期)?\s*" + NUMBER_TOKEN_RE.pattern,
            following_line,
        )
    match = same_line or continuation
    if not match:
        return "", "", "MISSING_VALUE"
    number = match.group("number")
    printed_unit = (match.group("unit") or "").replace("％", "%")
    unit = printed_unit or declared_unit
    binding = "SAME_LINE" if same_line else "NEXT_LINE"
    return number, unit, binding


def _metric_qualifier(evidence: str) -> str:
    compact = re.sub(r"\s+", "", evidence)
    if "扣除非经常性损益后" in compact or "扣非" in compact:
        return "DEDUCTED_NON_RECURRING"
    if "零售业务" in compact or "零售分部" in compact:
        return "RETAIL_SEGMENT"
    if "归属于本行股东" in compact or "归属于母公司股东" in compact:
        return "ATTRIBUTABLE_TO_PARENT"
    return "STANDARD"


def _scope(evidence: str) -> str:
    group = "本集团" in evidence or "集团口径" in evidence
    bank = "本行" in evidence or "母行口径" in evidence
    return "AMBIGUOUS" if group and bank else "GROUP" if group else "BANK" if bank else "UNKNOWN"


def _period_type(lines: list[str], line_index: int) -> str:
    context = re.sub(r"\s+", "", " ".join(lines[max(0, line_index - 15):line_index + 1]))
    if "分季度" in context or all(value in context for value in ("第一季度", "第二季度")):
        return "QUARTERLY"
    if "半年度" in context or "上半年" in context:
        return "SEMI_ANNUAL"
    return "ANNUAL"


def _binding_status(spec: MetricSpec, raw_unit: str, qualifier: str,
                    binding: str) -> str:
    if binding == "MISSING_VALUE":
        return binding
    normalized_unit = raw_unit.replace("％", "%")
    if spec.value_type in {"AMOUNT", "PERCENTAGE", "PER_SHARE", "COUNT_ACCOUNT", "COUNT_PERSON"} \
            and not normalized_unit:
        return "UNIT_MISSING"
    if spec.allowed_units and normalized_unit and normalized_unit not in spec.allowed_units:
        return "UNIT_MISMATCH"
    if spec.value_type == "AMOUNT" and normalized_unit in {"%", "个百分点", "个基点"}:
        return "UNIT_MISMATCH"
    if spec.value_type == "PERCENTAGE" and normalized_unit not in {"%", "个百分点", "个基点"}:
        return "UNIT_MISMATCH"
    if qualifier in {"RETAIL_SEGMENT", "DEDUCTED_NON_RECURRING"}:
        return "QUALIFIED_METRIC"
    return "BOUND"


def _ranges_from_ocr_text(page_texts: dict[int, str], total_pages: int) -> list[tuple[int, int, str]]:
    starts: list[tuple[int, str]] = []
    for key, aliases in TARGET_CHAPTERS.items():
        match = next(((page, alias) for page, text in sorted(page_texts.items())
                      for alias in aliases if alias in re.sub(r"\s+", "", text)), None)
        if match is None:
            return []
        starts.append((match[0], match[1]))
    starts.sort(key=lambda item: item[0])
    return [(start, starts[index + 1][0] - 1 if index + 1 < len(starts) else total_pages - 1, title)
            for index, (start, title) in enumerate(starts)]


def _records_from_texts(pdf_path: Path, specs: list[MetricSpec], selected_pages: list[int],
                        page_texts: dict[int, str], ranges: list[tuple[int, int, str]],
                        radius: int, requested_sections: list[str],
                        evidence_sources: dict[int, str]) -> tuple[list[dict[str, Any]], set[int]]:
    records: list[dict[str, Any]] = []
    fingerprints: set[tuple[Any, ...]] = set()
    hit_pages: set[int] = set()
    for page_index in selected_pages:
        page_number = page_index + 1
        lines = [clean(value) for value in page_texts.get(page_index, "").splitlines() if clean(value)]
        chapter = next((title for start, end, title in ranges if start <= page_index <= end), "")
        for line_index, line in enumerate(lines):
            for spec, keyword, _start, end in _alias_matches(line, specs):
                evidence = _evidence_window(lines, line_index, radius)
                if any(term in evidence for term in NOISE_TERMS):
                    continue
                declared_unit = _declared_unit(lines, line_index)
                following_line = lines[line_index + 1] if line_index + 1 < len(lines) else ""
                raw_value, raw_unit, value_binding = _bound_value(
                    line, end, following_line, declared_unit
                )
                local_context = (lines[line_index - 1] + " " if line_index > 0 else "") + line
                qualifier = _metric_qualifier(local_context)
                scope = _scope(local_context)
                period_type = _period_type(lines, line_index)
                report_years = [int(value) for value in dict.fromkeys(YEAR_RE.findall(evidence))]
                fingerprint = (page_number, spec.code, evidence, raw_value, raw_unit, qualifier)
                if fingerprint in fingerprints:
                    continue
                fingerprints.add(fingerprint)
                records.append({
                    "metricCode": spec.code,
                    "metricName": spec.name,
                    "section": chapter,
                    "requestedSections": requested_sections,
                    "page": page_number,
                    "matchedKeyword": keyword,
                    "evidence": evidence,
                    "numbers": NUMBER_RE.findall(evidence),
                    "rawValue": raw_value,
                    "rawUnit": raw_unit,
                    "unit": raw_unit or spec.unit,
                    "valueType": spec.value_type,
                    "reportYear": report_years[0] if len(report_years) == 1 else None,
                    "periodLabels": report_years,
                    "scope": scope,
                    "scopeDescription": spec.scope,
                    "metricQualifier": qualifier,
                    "periodType": period_type,
                    "valueBinding": value_binding,
                    "bindingStatus": _binding_status(
                        spec, raw_unit, qualifier, value_binding
                    ),
                    "source": pdf_path.name,
                    "evidenceSource": evidence_sources.get(page_index, "NATIVE_TEXT"),
                })
                hit_pages.add(page_number)
    return records, hit_pages


def extract_metrics(pdf_path: Path, metric_catalog: Any, requested_codes: Iterable[str] = (),
                    sections: Iterable[str] = ("1.3", "1.4", "1.5"), scan_mode: str = "auto",
                    context_lines: int = 1, ocr_enabled: bool = True,
                    ocr_provider=ocr_pdf_pages) -> dict[str, Any]:
    started = time.perf_counter()
    if scan_mode not in {"auto", "chapters", "full"}:
        raise ValueError("scanMode must be auto, chapters or full")
    specs = parse_catalog(metric_catalog, requested_codes)
    reader = PdfReader(str(pdf_path))
    if not reader.pages:
        raise ValueError("PDF contains no pages")
    ranges, routing_method = discover_page_ranges(reader, scan_mode)
    selected_pages = sorted({page for start, end, _ in ranges for page in range(start, end + 1)})
    radius = max(0, min(int(context_lines), 5))
    requested_sections = list(dict.fromkeys(str(value) for value in sections))
    page_texts = {index: reader.pages[index].extract_text() or "" for index in selected_pages}
    evidence_sources = {index: "NATIVE_TEXT" for index in selected_pages}
    pages_with_text = sum(1 for text in page_texts.values() if clean(text))
    text_ratio = pages_with_text / max(1, len(selected_pages))
    ocr_pages = 0
    ocr_error = ""
    if text_ratio < 0.8 and ocr_enabled:
        missing_pages = [index for index in selected_pages if not clean(page_texts[index])]
        try:
            recognized = ocr_provider(pdf_path, missing_pages)
            for index, text in recognized.items():
                if clean(text):
                    page_texts[index] = text
                    evidence_sources[index] = "OCR"
                    ocr_pages += 1
            ocr_ranges = _ranges_from_ocr_text(page_texts, len(reader.pages))
            if ocr_ranges:
                ranges = ocr_ranges
                routing_method = "ocr_headings"
                selected_pages = sorted({page for start, end, _ in ranges for page in range(start, end + 1)})
                for index in selected_pages:
                    if index not in page_texts:
                        page_texts[index] = ""
                        evidence_sources[index] = "NATIVE_TEXT"
            pages_with_text = sum(1 for index in selected_pages if clean(page_texts.get(index)))
            text_ratio = pages_with_text / max(1, len(selected_pages))
        except OcrUnavailableError as error:
            ocr_error = str(error)
        except Exception as error:
            ocr_error = f"OCR execution failed: {error}"

    records, hit_pages = _records_from_texts(
        pdf_path, specs, selected_pages, page_texts, ranges, radius, requested_sections, evidence_sources
    )
    found_codes = {record["metricCode"] for record in records}
    requested = {str(code) for code in requested_codes}
    if text_ratio >= 0.8 or records:
        status = "COMPLETED"
    elif ocr_enabled and ocr_error:
        status = "OCR_UNAVAILABLE"
    else:
        status = "OCR_REQUIRED"
    return {
        "status": status,
        "routing": {
            "method": routing_method,
            "fallback": routing_method == "full_fallback",
            "pageRanges": [
                {"section": title, "startPage": start + 1, "endPage": end + 1}
                for start, end, title in ranges
            ],
        },
        "records": records,
        "coverage": {
            "totalPages": len(reader.pages),
            "pagesScanned": len(selected_pages),
            "pagesWithText": pages_with_text,
            "pagesHit": len(hit_pages),
            "textPageRatio": round(text_ratio, 4),
            "records": len(records),
            "metricsFound": len(found_codes),
            "missingMetricCodes": sorted(requested - found_codes),
            "ocrRequired": text_ratio < 0.8 and not records,
            "ocrPages": ocr_pages,
            "ocrError": ocr_error,
        },
        "timing": {"totalMs": round((time.perf_counter() - started) * 1000)},
    }
