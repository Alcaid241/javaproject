package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractedFact;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import org.springframework.stereotype.Component;

/** Reconciles equivalent observations returned independently by page batches. */
@Component
public class LlmWikiFactDeduplicator {
  private static final BigDecimal MAX_RELATIVE_DIFFERENCE = new BigDecimal("0.001");

  public List<LlmWikiExtractedFact> deduplicate(List<LlmWikiExtractedFact> facts) {
    Map<String, List<LlmWikiExtractedFact>> groups = new LinkedHashMap<>();
    for (LlmWikiExtractedFact fact : facts) {
      List<LlmWikiExtractedFact> observations = groups.computeIfAbsent(groupKey(fact), ignored -> new ArrayList<>());
      int equivalent = indexOfEquivalent(observations, fact);
      if (equivalent < 0) observations.add(fact);
      else observations.set(equivalent, betterObservation(observations.get(equivalent), fact));
    }
    return groups.values().stream().flatMap(List::stream).toList();
  }

  private String groupKey(LlmWikiExtractedFact fact) {
    return normalize(fact.bank()) + '|' + fact.reportYear() + '|' + normalize(fact.metricCode())
        ;
  }

  private int indexOfEquivalent(List<LlmWikiExtractedFact> observations, LlmWikiExtractedFact candidate) {
    for (int index = 0; index < observations.size(); index++) {
      if (compatibleScope(observations.get(index).scope(), candidate.scope())
          && equivalentValue(observations.get(index), candidate)) return index;
    }
    return -1;
  }

  private boolean equivalentValue(LlmWikiExtractedFact left, LlmWikiExtractedFact right) {
    ComparableNumber a = comparableNumber(left.value(), left.unit());
    ComparableNumber b = comparableNumber(right.value(), right.unit());
    if (a == null || b == null || !a.dimension().equals(b.dimension())) {
      return comparableValue(left.value(), left.unit()).equals(comparableValue(right.value(), right.unit()));
    }
    if (a.value().compareTo(b.value()) == 0) return true;
    // A matching rounded display is not sufficient by itself. Merge only when the normalized
    // values differ by no more than 0.1% of the larger absolute value.
    BigDecimal baseline = a.value().abs().max(b.value().abs());
    if (baseline.signum() == 0) return false;
    BigDecimal allowedDifference = baseline.multiply(MAX_RELATIVE_DIFFERENCE);
    return a.value().subtract(b.value()).abs().compareTo(allowedDifference) <= 0;
  }

  private String comparableValue(String rawValue, String rawUnit) {
    ComparableNumber comparable = comparableNumber(rawValue, rawUnit);
    if (comparable != null) {
      return comparable.value().stripTrailingZeros().toPlainString() + ':' + comparable.dimension();
    }
    String value = normalize(rawValue).replace(",", "").replace("，", "");
    String unit = normalize(rawUnit).replace("％", "%");
    return value + ':' + unit;
  }

  private ComparableNumber comparableNumber(String rawValue, String rawUnit) {
    String value = normalize(rawValue).replace(",", "").replace("，", "");
    String unit = normalize(rawUnit).replace("％", "%");
    try {
      BigDecimal number = new BigDecimal(value.replace("%", ""));
      BigDecimal multiplier = switch (unit) {
        case "亿元" -> new BigDecimal("100000000");
        case "千万元" -> new BigDecimal("10000000");
        case "百万元" -> new BigDecimal("1000000");
        case "万元", "万人", "万户" -> new BigDecimal("10000");
        default -> BigDecimal.ONE;
      };
      String dimension = switch (unit) {
        case "亿元", "千万元", "百万元", "万元", "元" -> "money";
        case "万人", "人" -> "people";
        case "万户", "户" -> "accounts";
        case "%" -> "percent";
        default -> unit;
      };
      BigDecimal resolution = BigDecimal.ONE.scaleByPowerOfTen(-Math.max(0, number.scale())).multiply(multiplier);
      return new ComparableNumber(number.multiply(multiplier), resolution, dimension);
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  private LlmWikiExtractedFact betterObservation(
      LlmWikiExtractedFact left, LlmWikiExtractedFact right) {
    boolean leftHasScope = !normalizeScope(left.scope()).isBlank();
    boolean rightHasScope = !normalizeScope(right.scope()).isBlank();
    if (leftHasScope != rightHasScope) return rightHasScope ? right : left;
    ComparableNumber a = comparableNumber(left.value(), left.unit());
    ComparableNumber b = comparableNumber(right.value(), right.unit());
    if (a != null && b != null) {
      int precision = a.resolution().compareTo(b.resolution());
      if (precision > 0) return right;
      if (precision < 0) return left;
    }
    int leftLength = left.evidence() == null ? 0 : left.evidence().length();
    int rightLength = right.evidence() == null ? 0 : right.evidence().length();
    return rightLength > leftLength ? right : left;
  }

  private String normalize(String value) {
    return value == null ? "" : value.replaceAll("\\s+", "").trim().toLowerCase(Locale.ROOT);
  }

  private String normalizeScope(String value) {
    String scope = normalize(value).replace("口径", "");
    if (scope.matches(".*(本集团|集团|合并).*")) return "group";
    if (scope.matches(".*(本行|银行|母公司|公司).*")) return "bank";
    return scope;
  }

  private boolean compatibleScope(String left, String right) {
    String a = normalizeScope(left);
    String b = normalizeScope(right);
    return a.isBlank() || b.isBlank() || a.equals(b);
  }

  private record ComparableNumber(BigDecimal value, BigDecimal resolution, String dimension) {}
}
