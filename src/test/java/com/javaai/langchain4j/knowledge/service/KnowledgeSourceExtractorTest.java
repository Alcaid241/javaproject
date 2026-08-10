package com.javaai.langchain4j.knowledge.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KnowledgeSourceExtractorTest {

  private final KnowledgeSourceExtractor extractor = new KnowledgeSourceExtractor();

  @Test
  void separatesSourceLineFromEmbeddingText() {
    var result =
        extractor.extract(
            "vector-1", "2024年本集团实现营业收入531.12亿元。\n来源：年度报告第42页，主要会计数据", "上海银行2024年年度报告");

    assertThat(result.id()).isEqualTo("vector-1");
    assertThat(result.text()).isEqualTo("2024年本集团实现营业收入531.12亿元。");
    assertThat(result.source()).isEqualTo("年度报告第42页，主要会计数据");
    assertThat(result.documentName()).isEqualTo("上海银行2024年年度报告");
  }

  @Test
  void keepsOriginalTextWhenNoSourceMarkerExists() {
    var result = extractor.extract("vector-2", "营业收入为531.12亿元。", "上海银行2024年年度报告");

    assertThat(result.text()).isEqualTo("营业收入为531.12亿元。");
    assertThat(result.source()).isEmpty();
  }

  @Test
  void separatesInlineSourceAtEndOfSegment() {
    var result = extractor.extract("vector-inline", "营业收入为531.12亿元。 来源：年度报告第42页", "上海银行2024年年度报告");

    assertThat(result.text()).isEqualTo("营业收入为531.12亿元。");
    assertThat(result.source()).isEqualTo("年度报告第42页");
  }

  @Test
  void mergesMultipleDistinctSourceLines() {
    var result =
        extractor.extract("vector-3", "营业收入为531.12亿元。\n来源：年度报告第42页\n【来源】主要会计数据", "上海银行2024年年度报告");

    assertThat(result.source()).isEqualTo("年度报告第42页；主要会计数据");
    assertThat(result.text()).isEqualTo("营业收入为531.12亿元。");
  }

  @Test
  void movesOriginalEvidenceToSourceAndDropsParserMetadataFromText() {
    var result =
        extractor.extract(
            "vector-4",
            """
            来源文件：上海银行2024年年度报告.pdf
            PDF页码：42
            报告年度：2024
            指标代码：OPERATING_REVENUE
            指标名称：营业收入
            标准化数值：531.12亿元
            统计口径：GROUP
            证据来源：NATIVE_TEXT
            原文证据：本集团实现营业收入531.12亿元，
            同比增长4.2%。
            """,
            "上海银行2024年年度报告.pdf");

    assertThat(result.source()).isEqualTo("本集团实现营业收入531.12亿元，\n同比增长4.2%。");
    assertThat(result.text()).doesNotContain("NATIVE_TEXT", "原文证据", "来源文件", "PDF页码");
    assertThat(result.text()).contains("指标名称：营业收入", "标准化数值：531.12亿元");
  }

  @Test
  void keepsFollowingMetricRecordsOutOfPreviousSource() {
    var result =
        extractor.extract(
            "vector-5",
            """
            指标名称：核心一级资本充足率
            标准化数值：10.35%
            证据来源：NATIVE_TEXT
            原文证据：2023年核心一级资本充足率为10.35%。
            来源文件：上海银行2024年年度报告.pdf
            指标名称：一级资本充足率
            标准化数值：11.24%
            证据来源：NATIVE_TEXT
            原文证据：2023年一级资本充足率为11.24%。
            """,
            "上海银行2024年年度报告.pdf");

    assertThat(result.source()).isEqualTo("2023年核心一级资本充足率为10.35%。；2023年一级资本充足率为11.24%。");
    assertThat(result.text()).contains("核心一级资本充足率", "一级资本充足率", "10.35%", "11.24%");
    assertThat(result.text()).doesNotContain("原文证据", "NATIVE_TEXT", "来源文件");
  }
}
