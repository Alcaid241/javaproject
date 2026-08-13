package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import com.javaai.langchain4j.knowledge.llmwiki.model.*;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class LlmWikiFactValidatorTest {
  private final LlmWikiFactValidator validator =
      new LlmWikiFactValidator(new MetricDictionary(new ObjectMapper()));
  private static final String REQUIREMENTS = """
      目标指标字典：
      [{"canonicalName":"营业收入","aliases":["营收"]},
       {"canonicalName":"不良贷款率","aliases":["不良贷款比例"]}]
      """;

  @Test
  void acceptsFactWithEvidence() {
    var fact = new LlmWikiExtractedFact("某银行", 2024, "OPERATING_REVENUE", "营业收入", "营业收入", "集团", "1,234", "亿元", 2,
        "营业收入为1,234亿元", "EXTRACTED");
    assertThat(validator.validate(List.of(fact), List.of(new LlmWikiPage(2, "报告期内营业收入为 1,234 亿元。")),
        REQUIREMENTS)).containsExactly(fact);
  }

  @Test
  void acceptsNormalizedValue() {
    var fact = new LlmWikiExtractedFact("某银行", 2024, "NPL_RATIO", "不良贷款率", "不良贷款比例", "集团", "1.23", "%", 2,
        "不良贷款比例为百分之一点二三", "EXTRACTED");
    assertThat(validator.validate(List.of(fact),
        List.of(new LlmWikiPage(2, "报告期末，不良贷款比例为百分之一点二三。")),
        REQUIREMENTS)).containsExactly(fact);
  }

  @Test
  void letsThePromptDecideWhetherAnExtractedMetricIsInScope() {
    var fact = new LlmWikiExtractedFact("某银行", 2024, "EMPLOYEE_COUNT", "员工人数", "员工人数", "集团", "100", "人", 2,
        "员工人数100人", "EXTRACTED");
    assertThat(validator.validate(List.of(fact),
        List.of(new LlmWikiPage(2, "员工人数100人")), REQUIREMENTS)).containsExactly(fact);
  }

  @Test
  void acceptsTheMetricNameUsedInTheOriginalDocument() {
    var fact = new LlmWikiExtractedFact("某银行", 2024, "NPL_RATIO", "不良贷款率", "不良贷款比例", "集团", "1.23", "%", 2,
        "不良贷款比例为百分之一点二三", "EXTRACTED");
    assertThat(validator.validate(List.of(fact),
        List.of(new LlmWikiPage(2, "不良贷款比例为百分之一点二三")), REQUIREMENTS))
        .containsExactly(fact);
  }

  @Test
  void doesNotRequireEvidenceToMatchExtractedPdfTextVerbatim() {
    var fact = new LlmWikiExtractedFact("某银行", 2024, "NET_INTEREST_MARGIN", "净息差", "净息差", "集团", "1.42", "%", 2,
        "净息差为1.42%", "EXTRACTED");
    assertThat(validator.validate(List.of(fact),
        List.of(new LlmWikiPage(2, "净 息 差 1 . 4 2 ％")), REQUIREMENTS))
        .containsExactly(fact);
  }

  @Test
  void separatesDuplicatedUnitFromValue() {
    var fact = new LlmWikiExtractedFact("某银行", 2024, "WEIGHTED_AVERAGE_ROE",
        "加权平均净资产收益率", "加权平均净资产收益率", "集团", "11.80%", "%", 2,
        "加权平均净资产收益率11.80%", "EXTRACTED");
    var expected = new LlmWikiExtractedFact("某银行", 2024, "WEIGHTED_AVERAGE_ROE",
        "加权平均净资产收益率", "加权平均净资产收益率", "集团", "11.80", "%", 2,
        "加权平均净资产收益率11.80%", "EXTRACTED");

    assertThat(validator.validate(List.of(fact), List.of(new LlmWikiPage(2, "任意解析文本")),
        REQUIREMENTS)).containsExactly(expected);
  }

  @Test
  void convertsAccountingParenthesesToLeadingMinus() {
    var fact = new LlmWikiExtractedFact("某银行", 2024, "INVESTING_CASH_FLOW_NET",
        "投资活动产生的现金流量净额", "投资活动产生的现金流量净额", "本集团",
        "（51,603,223）", "千元", 2, "投资活动产生的现金流量净额(51,603,223)千元", "EXTRACTED");
    var expected = new LlmWikiExtractedFact("某银行", 2024, "INVESTING_CASH_FLOW_NET",
        "投资活动产生的现金流量净额", "投资活动产生的现金流量净额", "本集团",
        "-51,603,223", "千元", 2, "投资活动产生的现金流量净额(51,603,223)千元", "EXTRACTED");

    assertThat(validator.validate(List.of(fact), List.of(new LlmWikiPage(2, "任意解析文本")),
        REQUIREMENTS)).containsExactly(expected);
  }

  @Test
  void completesMissingMetricIdentityFromTheDictionary() {
    var legacy = new LlmWikiExtractedFact("某银行", 2024, null, null, "净利润", "集团",
        "12.3", "亿元", 2, "净利润12.3亿元", "EXTRACTED");
    var expected = new LlmWikiExtractedFact("某银行", 2024, "NET_PROFIT", "净利润",
        "净利润", "集团", "12.3", "亿元", 2, "净利润12.3亿元", "EXTRACTED");

    assertThat(validator.validate(List.of(legacy), List.of(new LlmWikiPage(2, "任意解析文本")),
        REQUIREMENTS)).containsExactly(expected);
  }

  @Test
  void skipsAnObservationThatCannotBeMappedUniquely() {
    var ambiguous = new LlmWikiExtractedFact("某银行", 2024, null, null, "拨备率", "集团",
        "2.5", "%", 2, "拨备率2.5%", "EXTRACTED");

    assertThat(validator.validate(List.of(ambiguous), List.of(new LlmWikiPage(2, "任意解析文本")),
        REQUIREMENTS)).isEmpty();
  }

  @Test
  void ignoresNotFoundMarkersBecauseTheyAreNotKnowledgeFacts() {
    var missing = new LlmWikiExtractedFact("某银行", 2024, "OPERATING_REVENUE", "营业收入", "营业收入", "集团", "", "", null,
        "", "NOT_FOUND");
    assertThat(validator.validate(List.of(missing), List.of(new LlmWikiPage(1, "无相关数据")),
        REQUIREMENTS)).isEmpty();
  }
}
