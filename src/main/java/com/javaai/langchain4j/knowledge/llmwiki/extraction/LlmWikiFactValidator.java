package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractedFact;
import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiPage;
import com.javaai.langchain4j.knowledge.metric.BankMetricDefinition;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class LlmWikiFactValidator {
  private final MetricDictionary dictionary;

  public LlmWikiFactValidator(MetricDictionary dictionary) {
    this.dictionary = dictionary;
  }

  public List<LlmWikiExtractedFact> validate(
      List<LlmWikiExtractedFact> facts, List<LlmWikiPage> pages, String requirements) {
    Map<Integer, LlmWikiPage> byPage = pages.stream().collect(Collectors.toMap(LlmWikiPage::number, Function.identity()));
    return facts.stream()
        .filter(fact -> fact != null && !"NOT_FOUND".equalsIgnoreCase(fact.status()))
        .map(fact -> validate(fact, byPage, requirements))
        .filter(java.util.Objects::nonNull).distinct().toList();
  }

  private LlmWikiExtractedFact validate(
      LlmWikiExtractedFact fact, Map<Integer, LlmWikiPage> pages, String requirements) {
    if (fact == null || blank(fact.metricName()) || blank(fact.value())) return null;
    BankMetricDefinition metric = resolveMetric(fact);
    if (metric == null) return null;
    String status = blank(fact.status()) ? "EXTRACTED" : fact.status().trim().toUpperCase();
    if (!java.util.Set.of("EXTRACTED", "CONFLICT").contains(status)) {
      throw new IllegalArgumentException("不支持的抽取事实状态：" + status);
    }
    LlmWikiPage page = pages.get(fact.page());
    if (page == null) throw new IllegalArgumentException("抽取事实页码无效：" + fact.page());
    if (blank(fact.evidence())) {
      throw new IllegalArgumentException("抽取事实缺少原文证据：" + fact.metricName());
    }
    ValueAndUnit separated = separateValueAndUnit(fact.value(), fact.unit());
    return new LlmWikiExtractedFact(
        trim(fact.bank()), fact.reportYear(), metric.code(), metric.canonicalName(),
        fact.metricName().trim(), trim(fact.scope()),
        separated.value(), separated.unit(), fact.page(), fact.evidence().trim(),
        status);
  }

  private BankMetricDefinition resolveMetric(LlmWikiExtractedFact fact) {
    if (!blank(fact.metricCode())) {
      var byCode = dictionary.findByCode(fact.metricCode().trim());
      if (byCode.isPresent()) return byCode.get();
    }
    for (String candidate : List.of(trim(fact.metricName()), trim(fact.canonicalName()))) {
      if (candidate.isBlank()) continue;
      List<BankMetricDefinition> matches = dictionary.findByAlias(candidate);
      if (matches.size() == 1) return matches.get(0);
    }
    return null;
  }

  private ValueAndUnit separateValueAndUnit(String rawValue, String rawUnit) {
    String value = trim(rawValue).replace('％', '%');
    String unit = trim(rawUnit).replace('％', '%');
    String[] knownUnits = {"元/股", "亿元", "千万元", "百万元", "万元", "万人", "万户", "元", "人", "户", "%"};
    for (String known : knownUnits) {
      if (value.endsWith(known)) {
        value = value.substring(0, value.length() - known.length()).trim();
        if (unit.isBlank()) unit = known;
        break;
      }
    }
    while ("%".equals(unit) && value.endsWith("%")) {
      value = value.substring(0, value.length() - 1).trim();
    }
    value = normalizeAccountingNegative(value);
    return new ValueAndUnit(value, unit);
  }

  /** Converts financial-statement parentheses to the canonical leading-minus representation. */
  private String normalizeAccountingNegative(String value) {
    String normalized = trim(value).replace('（', '(').replace('）', ')');
    if (normalized.length() >= 2 && normalized.startsWith("(") && normalized.endsWith(")")) {
      String magnitude = normalized.substring(1, normalized.length() - 1).trim();
      if (magnitude.matches("[+-]?[0-9][0-9,，]*(?:\\.[0-9]+)?")) {
        magnitude = magnitude.replaceFirst("^[+-]", "");
        return "-" + magnitude;
      }
    }
    return normalized;
  }

  private boolean blank(String value) { return value == null || value.isBlank(); }
  private String trim(String value) { return value == null ? "" : value.trim(); }
  private record ValueAndUnit(String value, String unit) {}
}
