/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.knowledge.metric;

import java.util.List;

public record MetricNormalizationResult(
    List<MetricMatch> matches,
    List<BankMetricDefinition> normalizedMetrics,
    List<MetricMatch> ambiguous,
    List<String> unknown) {
  public MetricNormalizationResult {
    matches = matches == null ? List.of() : List.copyOf(matches);
    normalizedMetrics = normalizedMetrics == null ? List.of() : List.copyOf(normalizedMetrics);
    ambiguous = ambiguous == null ? List.of() : List.copyOf(ambiguous);
    unknown = unknown == null ? List.of() : List.copyOf(unknown);
  }

  public boolean requiresClarification() {
    return !ambiguous.isEmpty();
  }
}
