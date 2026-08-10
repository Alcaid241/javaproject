/** 文件职责：对年报解析器输出执行确定性字段校验、单位归一化和冲突隔离。 */
package com.javaai.langchain4j.knowledge.annualreport.provider.builtin;

import com.javaai.langchain4j.knowledge.metric.BankMetricDefinition;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.annualreport.ValidatedMetricCandidate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Deterministic validation gate between untrusted parser output and graph ingestion. */
@Component
public class AnnualReportMetricCandidateValidator {
  private static final Pattern YEAR = Pattern.compile("(?<!\\d)(20\\d{2})(?!\\d)");
  private static final Pattern NUMBER =
      Pattern.compile(
          "[-+]?\\d[\\d,]*(?:\\.\\d+)?\\s*"
              + "(亿元|百万元|万元|千元|元|亿户|万户|户|万人|万名|人|%|％|元/股|元／股)?");
  private static final Pattern NUMBER_WITH_UNIT =
      Pattern.compile(
          "[-+]?\\d[\\d,]*(?:\\.\\d+)?\\s*"
              + "(亿元|百万元|万元|千元|元|亿户|万户|户|万人|万名|人|%|％|元/股|元／股)");
  private final MetricDictionary dictionary;

  public AnnualReportMetricCandidateValidator(MetricDictionary dictionary) {
    this.dictionary = dictionary;
  }

  public List<ValidatedMetricCandidate> validate(
      String fileName, List<Map<String, Object>> records) {
    List<ValidatedMetricCandidate> result = new ArrayList<>();
    for (Map<String, Object> record : records) result.add(validateOne(fileName, record));
    markTechnicalDuplicates(result);
    markConflictingFacts(result);
    return List.copyOf(result);
  }

  /** 同页同原文的重复别名命中只保留一个有效事实，其余记录继续留在审计表。 */
  private void markTechnicalDuplicates(List<ValidatedMetricCandidate> result) {
    Set<String> seen = new LinkedHashSet<>();
    for (int index = 0; index < result.size(); index++) {
      ValidatedMetricCandidate item = result.get(index);
      if (item.status() != ValidatedMetricCandidate.Status.VALID) continue;
      String fingerprint =
          String.join(
              "|",
              item.metricCode(),
              String.valueOf(item.reportYear()),
              item.scope(),
              item.valueType(),
              item.qualifier(),
              item.periodType(),
              String.valueOf(item.page()),
              String.valueOf(item.normalizedValue()),
              item.evidence());
      if (!seen.add(fingerprint)) {
        result.set(
            index,
            item.withStatus(
                ValidatedMetricCandidate.Status.DUPLICATE_EVIDENCE,
                "DUPLICATE_EVIDENCE"));
      }
    }
  }

  /** 只有相同指标、年度、范围、数值类型、限定词和期间粒度下的不同值才构成冲突。 */
  private void markConflictingFacts(List<ValidatedMetricCandidate> result) {
    Map<String, List<Integer>> groups = new LinkedHashMap<>();
    for (int index = 0; index < result.size(); index++) {
      ValidatedMetricCandidate item = result.get(index);
      if (item.status() != ValidatedMetricCandidate.Status.VALID) continue;
      groups
          .computeIfAbsent(
              String.join(
                  "|",
                  item.metricCode(),
                  String.valueOf(item.reportYear()),
                  item.scope(),
                  item.valueType(),
                  item.qualifier(),
                  item.periodType()),
              ignored -> new ArrayList<>())
          .add(index);
    }
    for (List<Integer> indexes : groups.values()) {
      long distinct = indexes.stream().map(i -> result.get(i).normalizedValue()).distinct().count();
      if (distinct <= 1) continue;
      for (int index : indexes) {
        result.set(
            index,
            result
                .get(index)
                .withStatus(ValidatedMetricCandidate.Status.CONFLICT, "VALUE_CONFLICT"));
      }
    }
  }

  private ValidatedMetricCandidate validateOne(String fileName, Map<String, Object> record) {
    List<String> issues = new ArrayList<>();
    String code = value(record, "metricCode");
    String name = value(record, "metricName");
    String evidence = value(record, "evidence");
    int page = integer(record.get("page"));
    BankMetricDefinition definition = dictionary.findByCode(code).orElse(null);
    if (definition == null) issues.add("UNKNOWN_METRIC_CODE");
    if (evidence.isBlank()) issues.add("MISSING_EVIDENCE");
    if (page < 1) issues.add("INVALID_PAGE");

    String bindingStatus = defaultValue(record, "bindingStatus", "LEGACY");
    ParsedNumber number = parsedNumber(record, evidence);
    if (number.value() == null) issues.add("MISSING_NUMERIC_VALUE");
    String valueType =
        defaultValue(
            record, "valueType", definition == null ? "NUMBER" : valueType(definition.unit()));
    if (!number.rawUnit().isBlank() && !unitMatches(valueType, number.rawUnit())) {
      issues.add("UNIT_MISMATCH");
    }
    if ("UNIT_MISMATCH".equals(bindingStatus)) issues.add("UNIT_MISMATCH");
    if ("UNIT_MISSING".equals(bindingStatus)
        || (number.value() != null && number.rawUnit().isBlank() && requiresUnit(valueType))) {
      issues.add("UNIT_MISSING");
    }

    int reportYear = integer(record.get("reportYear"));
    if (reportYear == 0) reportYear = year(fileName + " " + evidence);
    if (reportYear == 0) issues.add("MISSING_REPORT_YEAR");
    String scope = normalizedScope(value(record, "scope"), evidence);
    if ("AMBIGUOUS".equals(scope)) issues.add("AMBIGUOUS_SCOPE");
    else if ("UNKNOWN".equals(scope)) issues.add("SCOPE_UNKNOWN");
    String qualifier = defaultValue(record, "metricQualifier", "STANDARD");
    String periodType = defaultValue(record, "periodType", periodType(evidence));
    if (!"ANNUAL".equals(periodType)) issues.add("AMBIGUOUS_PERIOD");
    if ("QUALIFIED_METRIC".equals(bindingStatus)
        || !qualifierMatches(code, qualifier)) issues.add("METRIC_QUALIFIER_MISMATCH");

    ValidatedMetricCandidate.Status status = status(bindingStatus, issues);
    return new ValidatedMetricCandidate(
        code,
        name,
        number.rawValue(),
        number.rawUnit(),
        number.value(),
        number.normalizedUnit(),
        reportYear,
        scope,
        valueType,
        qualifier,
        bindingStatus,
        periodType,
        page,
        evidence,
        value(record, "evidenceSource"),
        status,
        List.copyOf(new LinkedHashSet<>(issues)));
  }

  private ValidatedMetricCandidate.Status status(String bindingStatus, List<String> issues) {
    if (issues.stream()
        .anyMatch(
            issue ->
                Set.of(
                        "UNKNOWN_METRIC_CODE",
                        "MISSING_EVIDENCE",
                        "INVALID_PAGE",
                        "MISSING_NUMERIC_VALUE",
                        "MISSING_REPORT_YEAR",
                        "INVALID_NUMBER_OR_UNIT")
                    .contains(issue))) return ValidatedMetricCandidate.Status.REJECTED;
    if (issues.contains("UNIT_MISMATCH") || issues.contains("UNIT_MISSING"))
      return ValidatedMetricCandidate.Status.UNIT_MISMATCH;
    if ("QUALIFIED_METRIC".equals(bindingStatus)
        || issues.contains("METRIC_QUALIFIER_MISMATCH"))
      return ValidatedMetricCandidate.Status.METRIC_MISMATCH;
    if (issues.contains("AMBIGUOUS_PERIOD"))
      return ValidatedMetricCandidate.Status.AMBIGUOUS_PERIOD;
    if (issues.contains("AMBIGUOUS_SCOPE") || issues.contains("SCOPE_UNKNOWN"))
      return ValidatedMetricCandidate.Status.AMBIGUOUS_SCOPE;
    return ValidatedMetricCandidate.Status.VALID;
  }

  private ParsedNumber parsedNumber(Map<String, Object> record, String evidence) {
    String suppliedValue = value(record, "rawValue");
    String suppliedUnit = normalizeUnit(value(record, "rawUnit"));
    if (!suppliedValue.isBlank()) return normalize(suppliedValue, suppliedUnit);
    String legacyText = preferredNumberText(record, evidence);
    Matcher matcher = NUMBER.matcher(legacyText);
    if (!matcher.find()) return ParsedNumber.empty();
    String raw = matcher.group();
    String unit = normalizeUnit(matcher.group(1) == null ? value(record, "unit") : matcher.group(1));
    return normalize(raw, unit);
  }

  private ParsedNumber normalize(String rawValue, String rawUnit) {
    String unit = normalizeUnit(rawUnit);
    try {
      String numeric = rawValue.replace(unit, "").replace(",", "").trim();
      BigDecimal normalized = new BigDecimal(numeric).multiply(multiplier(unit));
      return new ParsedNumber(rawValue.trim(), unit, normalized, baseUnit(unit));
    } catch (RuntimeException error) {
      return new ParsedNumber(rawValue.trim(), unit, null, "");
    }
  }

  private String preferredNumberText(Map<String, Object> record, String evidence) {
    String keyword = value(record, "matchedKeyword");
    int at = keyword.isBlank() ? -1 : evidence.indexOf(keyword);
    String nearby = at < 0 ? evidence : evidence.substring(at, Math.min(evidence.length(), at + 160));
    Matcher strict = NUMBER_WITH_UNIT.matcher(nearby);
    if (strict.find()) return strict.group();
    Object supplied = record.get("numbers");
    if (supplied instanceof List<?> values) {
      for (Object candidate : values) {
        Matcher matcher = NUMBER_WITH_UNIT.matcher(String.valueOf(candidate));
        if (matcher.find()) return matcher.group();
      }
    }
    return nearby;
  }

  private boolean qualifierMatches(String code, String qualifier) {
    if ("STANDARD".equals(qualifier)) return true;
    return "NET_PROFIT_ATTRIBUTABLE_TO_PARENT".equals(code)
        && "ATTRIBUTABLE_TO_PARENT".equals(qualifier);
  }

  private String normalizedScope(String supplied, String evidence) {
    if (Set.of("GROUP", "BANK", "AMBIGUOUS", "UNKNOWN").contains(supplied)) return supplied;
    boolean group = evidence.contains("本集团") || evidence.contains("集团口径");
    boolean bank = evidence.contains("本行") || evidence.contains("母行口径");
    return group && bank ? "AMBIGUOUS" : group ? "GROUP" : bank ? "BANK" : "UNKNOWN";
  }

  private String periodType(String evidence) {
    return evidence.contains("季度") ? "QUARTERLY" : evidence.contains("半年度") ? "SEMI_ANNUAL" : "ANNUAL";
  }

  private String valueType(String unit) {
    String normalized = normalizeUnit(unit);
    if ("%".equals(normalized)) return "PERCENTAGE";
    if ("元/股".equals(normalized)) return "PER_SHARE";
    if (normalized.endsWith("元")) return "AMOUNT";
    if (normalized.endsWith("户")) return "COUNT_ACCOUNT";
    if (normalized.endsWith("人") || normalized.endsWith("名")) return "COUNT_PERSON";
    return "NUMBER";
  }

  private boolean unitMatches(String valueType, String unit) {
    String normalized = normalizeUnit(unit);
    return switch (valueType) {
      case "AMOUNT" -> Set.of("元", "千元", "万元", "百万元", "亿元").contains(normalized);
      case "PERCENTAGE" -> Set.of("%", "个百分点", "个基点").contains(normalized);
      case "PER_SHARE" -> "元/股".equals(normalized);
      case "COUNT_ACCOUNT" -> Set.of("户", "万户", "亿户").contains(normalized);
      case "COUNT_PERSON" -> Set.of("人", "名", "万人", "万名").contains(normalized);
      default -> true;
    };
  }

  private boolean requiresUnit(String valueType) {
    return !"NUMBER".equals(valueType);
  }

  private BigDecimal multiplier(String unit) {
    return switch (normalizeUnit(unit)) {
      case "亿元", "亿户" -> new BigDecimal("100000000");
      case "百万元" -> new BigDecimal("1000000");
      case "万元", "万户", "万人", "万名" -> new BigDecimal("10000");
      case "千元" -> new BigDecimal("1000");
      default -> BigDecimal.ONE;
    };
  }

  private String baseUnit(String unit) {
    String normalized = normalizeUnit(unit);
    if (Set.of("元", "千元", "万元", "百万元", "亿元").contains(normalized)) return "元";
    if (normalized.endsWith("户")) return "户";
    if (normalized.endsWith("人") || normalized.endsWith("名")) return "人";
    return normalized;
  }

  private String normalizeUnit(String unit) {
    return unit == null ? "" : unit.trim().replace('％', '%').replace("／", "/");
  }

  private int year(String text) {
    Matcher matcher = YEAR.matcher(text);
    return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
  }

  private int integer(Object value) {
    try {
      return value == null ? 0 : Integer.parseInt(String.valueOf(value));
    } catch (RuntimeException ignored) {
      return 0;
    }
  }

  private String defaultValue(Map<String, Object> record, String key, String fallback) {
    String result = value(record, key);
    return result.isBlank() ? fallback : result;
  }

  private String value(Map<String, Object> record, String key) {
    return record.get(key) == null ? "" : String.valueOf(record.get(key)).trim();
  }

  private record ParsedNumber(
      String rawValue, String rawUnit, BigDecimal value, String normalizedUnit) {
    static ParsedNumber empty() {
      return new ParsedNumber("", "", null, "");
    }
  }
}
