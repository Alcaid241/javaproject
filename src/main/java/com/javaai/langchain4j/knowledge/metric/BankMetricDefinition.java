/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.metric;

import java.util.List;

public record BankMetricDefinition(
    String code,
    String canonicalName,
    List<String> aliases,
    String unit,
    String formula,
    String scopeDescription) {
  public BankMetricDefinition {
    aliases = aliases == null ? List.of() : List.copyOf(aliases);
  }
}
