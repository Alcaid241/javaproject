/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.metric;

import java.util.List;

public record MetricMatch(
    String original,
    MetricMatchStatus status,
    BankMetricDefinition metric,
    List<BankMetricDefinition> candidates) {
  public MetricMatch {
    candidates = candidates == null ? List.of() : List.copyOf(candidates);
  }
}
