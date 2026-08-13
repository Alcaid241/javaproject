package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractedFact;
import java.util.List;
import org.junit.jupiter.api.Test;

class LlmWikiFactDeduplicatorTest {
  private final LlmWikiFactDeduplicator deduplicator = new LlmWikiFactDeduplicator();

  @Test
  void mergesEquivalentValuesAcrossBatchesAndUnits() {
    var shortEvidence = fact("营业收入", "1", "亿元", 8, "营业收入1亿元");
    var completeEvidence = fact("营业收入", "10000", "万元", 16,
        "本集团本年度实现营业收入10000万元");

    assertThat(deduplicator.deduplicate(List.of(shortEvidence, completeEvidence)))
        .containsExactly(completeEvidence);
  }

  @Test
  void keepsDifferentValuesAsSeparateObservations() {
    var current = fact("净息差", "1.42", "%", 8, "净息差1.42%");
    var previous = fact("净息差", "1.35", "%", 16, "净息差1.35%");

    assertThat(deduplicator.deduplicate(List.of(current, previous)))
        .containsExactly(current, previous);
  }

  @Test
  void mergesEquivalentScopesAndRoundingDifferences() {
    var rounded = fact("营业收入", "100", "亿元", 8, "集团营业收入100亿元");
    var precise = new LlmWikiExtractedFact(
        "某银行", 2024, "OPERATING_REVENUE", "营业收入", "营收", "本集团口径",
        "100.04", "亿元", 16, "本集团营业收入100.04亿元", "EXTRACTED");

    assertThat(deduplicator.deduplicate(List.of(rounded, precise))).containsExactly(precise);
  }

  @Test
  void keepsRoundedValuesWhenRelativeDifferenceExceedsPointOnePercent() {
    var rounded = fact("营业收入", "100", "亿元", 8, "集团营业收入100亿元");
    var materiallyDifferent = new LlmWikiExtractedFact(
        "某银行", 2024, "OPERATING_REVENUE", "营业收入", "营收", "本集团口径",
        "100.2", "亿元", 16, "本集团营业收入100.2亿元", "CONFLICT");

    assertThat(deduplicator.deduplicate(List.of(rounded, materiallyDifferent)))
        .containsExactly(rounded, materiallyDifferent);
  }

  @Test
  void mergesValuesAtPointOnePercentRelativeDifferenceBoundary() {
    var left = fact("营业收入", "99.9", "亿元", 8, "集团营业收入99.9亿元");
    var right = fact("营业收入", "100", "亿元", 16, "集团营业收入100亿元");

    assertThat(deduplicator.deduplicate(List.of(left, right))).containsExactly(left);
  }

  @Test
  void mergesSameValueWhenOneObservationHasNoScope() {
    var unspecified = new LlmWikiExtractedFact(
        "某银行", 2024, "BASIC_EPS", "基本每股收益", "基本每股收益", "",
        "1.48", "元/股", 8, "基本每股收益1.48元/股", "EXTRACTED");
    var scoped = new LlmWikiExtractedFact(
        "某银行", 2024, "BASIC_EPS", "基本每股收益", "基本每股收益", "集团",
        "1.48", "元/股", 16, "本集团基本每股收益为1.48元/股", "EXTRACTED");

    assertThat(deduplicator.deduplicate(List.of(unspecified, scoped))).containsExactly(scoped);
  }

  private LlmWikiExtractedFact fact(
      String metric, String value, String unit, int page, String evidence) {
    String code = "净息差".equals(metric) ? "NET_INTEREST_MARGIN" : "OPERATING_REVENUE";
    return new LlmWikiExtractedFact(
        "某银行", 2024, code, metric, metric, "集团", value, unit, page, evidence, "EXTRACTED");
  }
}
