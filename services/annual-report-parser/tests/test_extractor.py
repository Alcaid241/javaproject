import tempfile
import unittest
from pathlib import Path

from pypdf import PdfWriter

from annual_report_parser.extractor import _records_from_texts, extract_metrics, parse_catalog


CATALOG = [{
    "code": "OPERATING_REVENUE",
    "name": "营业收入",
    "aliases": ["营收"],
    "unit": "元",
    "scope": "合并口径",
}]


class ExtractorTest(unittest.TestCase):
    def test_catalog_is_supplied_by_java_and_filtered(self):
        specs = parse_catalog(CATALOG, ["OPERATING_REVENUE"])
        self.assertEqual("营业收入", specs[0].name)
        with self.assertRaisesRegex(ValueError, "missing requested codes"):
            parse_catalog(CATALOG, ["NOT_REGISTERED"])

    def test_blank_pdf_reports_ocr_requirement(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "blank.pdf"
            writer = PdfWriter()
            writer.add_blank_page(width=100, height=100)
            with path.open("wb") as output:
                writer.write(output)
            result = extract_metrics(path, CATALOG, ["OPERATING_REVENUE"])
        self.assertEqual("OCR_UNAVAILABLE", result["status"])
        self.assertTrue(result["coverage"]["ocrRequired"])
        self.assertIn("tesseract", result["coverage"]["ocrError"].lower())
        self.assertEqual("full_fallback", result["routing"]["method"])

    def test_blank_pdf_is_reparsed_with_configured_ocr_provider(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "招商银行2025年报.pdf"
            writer = PdfWriter()
            writer.add_blank_page(width=100, height=100)
            with path.open("wb") as output:
                writer.write(output)
            result = extract_metrics(path, CATALOG, ["OPERATING_REVENUE"],
                                     ocr_provider=lambda _path, pages: {
                                         pages[0]: f"本集团{CATALOG[0]['name']} 100亿元"
                                     })
        self.assertEqual("COMPLETED", result["status"])
        self.assertEqual(1, result["coverage"]["ocrPages"])
        self.assertEqual("OCR", result["records"][0]["evidenceSource"])

    def test_binds_parent_profit_to_same_line_value_and_table_unit(self):
        specs = parse_catalog([
            {
                "code": "NET_PROFIT",
                "name": "净利润",
                "aliases": ["净利"],
                "unit": "元",
                "valueType": "AMOUNT",
                "allowedUnits": ["元", "万元", "百万元", "亿元"],
            },
            {
                "code": "NET_PROFIT_ATTRIBUTABLE_TO_PARENT",
                "name": "归母净利润",
                "aliases": ["归属于本行股东的净利润", "归属于母公司股东的净利润"],
                "unit": "元",
                "valueType": "AMOUNT",
                "allowedUnits": ["元", "万元", "百万元", "亿元"],
            },
        ])

        records, _ = _records_from_texts(
            Path("平安银行2021年年度报告.pdf"),
            specs,
            [0],
            {0: "单位：百万元\n归属于本行股东的净利润 10,132 7,451 11,552"},
            [(0, 0, "会计数据和财务指标")],
            1,
            ["1.3"],
            {0: "NATIVE_TEXT"},
        )

        self.assertEqual(1, len(records))
        self.assertEqual("NET_PROFIT_ATTRIBUTABLE_TO_PARENT", records[0]["metricCode"])
        self.assertEqual("10,132", records[0]["rawValue"])
        self.assertEqual("百万元", records[0]["rawUnit"])
        self.assertEqual("ATTRIBUTABLE_TO_PARENT", records[0]["metricQualifier"])
        self.assertEqual("BOUND", records[0]["bindingStatus"])

    def test_marks_growth_rate_and_segment_profit_as_non_standard_candidates(self):
        specs = parse_catalog([{
            "code": "NET_PROFIT",
            "name": "净利润",
            "aliases": ["净利"],
            "unit": "元",
            "valueType": "AMOUNT",
            "allowedUnits": ["元", "万元", "百万元", "亿元"],
        }])
        text = (
            "净利润同比增长 25.6%\n"
            "零售业务净利润 214.98亿元，同比增长17.3%"
        )

        records, _ = _records_from_texts(
            Path("report.pdf"), specs, [0], {0: text}, [(0, 0, "管理层讨论与分析")],
            0, ["1.3"], {0: "NATIVE_TEXT"}
        )

        self.assertEqual(2, len(records))
        self.assertEqual("UNIT_MISMATCH", records[0]["bindingStatus"])
        self.assertEqual("%", records[0]["rawUnit"])
        self.assertEqual("RETAIL_SEGMENT", records[1]["metricQualifier"])
        self.assertEqual("QUALIFIED_METRIC", records[1]["bindingStatus"])

    def test_collapses_multiple_alias_hits_in_the_same_evidence(self):
        specs = parse_catalog([{
            "code": "OPERATING_REVENUE",
            "name": "营业收入",
            "aliases": ["营收"],
            "unit": "元",
            "valueType": "AMOUNT",
            "allowedUnits": ["元", "亿元"],
        }])

        records, _ = _records_from_texts(
            Path("report.pdf"), specs, [0], {0: "营业收入（营收）100亿元"},
            [(0, 0, "会计数据和财务指标")], 0, ["1.3"], {0: "NATIVE_TEXT"}
        )

        self.assertEqual(1, len(records))
        self.assertEqual("营业收入", records[0]["matchedKeyword"])
        self.assertEqual("100", records[0]["rawValue"])

    def test_does_not_bind_a_year_from_surrounding_evidence_as_metric_value(self):
        specs = parse_catalog([{
            "code": "NET_PROFIT",
            "name": "净利润",
            "aliases": [],
            "unit": "元",
            "valueType": "AMOUNT",
            "allowedUnits": ["元", "亿元"],
        }])

        records, _ = _records_from_texts(
            Path("report.pdf"), specs, [0],
            {0: "2021年经营情况\n本年实现净利润及利润分配所致"},
            [(0, 0, "管理层讨论与分析")], 1, ["1.3"], {0: "NATIVE_TEXT"}
        )

        self.assertEqual(1, len(records))
        self.assertEqual("", records[0]["rawValue"])
        self.assertEqual("MISSING_VALUE", records[0]["bindingStatus"])


if __name__ == "__main__":
    unittest.main()
