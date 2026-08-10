/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.metric;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class MetricNormalizer {

  private final MetricDictionary dictionary;

  public MetricNormalizer(MetricDictionary dictionary) {
    this.dictionary = dictionary;
  }

  public MetricNormalizationResult normalize(List<String> metricNames) {
    if (metricNames == null || metricNames.isEmpty()) {
      return new MetricNormalizationResult(List.of(), List.of(), List.of(), List.of());
    }

    List<MetricMatch> matches = new ArrayList<>();
    Map<String, BankMetricDefinition> normalized = new LinkedHashMap<>();
    List<MetricMatch> ambiguous = new ArrayList<>();
    List<String> unknown = new ArrayList<>();

    metricNames.stream()
        .filter(java.util.Objects::nonNull)
        .distinct()
        .forEach(
            original -> {
              List<BankMetricDefinition> candidates = dictionary.findByAlias(original);
              MetricMatch match;
              if (candidates.isEmpty()) {
                match = new MetricMatch(original, MetricMatchStatus.UNKNOWN, null, List.of());
                unknown.add(original);
              } else if (candidates.size() > 1) {
                match = new MetricMatch(original, MetricMatchStatus.AMBIGUOUS, null, candidates);
                ambiguous.add(match);
              } else {
                BankMetricDefinition metric = candidates.get(0);
                match = new MetricMatch(original, MetricMatchStatus.MATCHED, metric, candidates);
                normalized.putIfAbsent(metric.code(), metric);
              }
              matches.add(match);
            });

    return new MetricNormalizationResult(
        matches, List.copyOf(normalized.values()), ambiguous, unknown);
  }

  public String clarificationMessage(MetricNormalizationResult result) {
    if (!result.requiresClarification()) return null;
    List<String> questions =
        result.ambiguous().stream()
            .map(
                match ->
                    "“"
                        + match.original()
                        + "”是指"
                        + String.join(
                            "、",
                            match.candidates().stream()
                                .map(BankMetricDefinition::canonicalName)
                                .toList())
                        + "中的哪一个")
            .toList();
    return "为确保指标口径准确，请确认：" + String.join("；", questions) + "？";
  }
}
