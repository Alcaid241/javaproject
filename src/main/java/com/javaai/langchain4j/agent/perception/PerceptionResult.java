/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.perception;

import com.javaai.langchain4j.contract.VersionedContract;
import java.util.List;

public record PerceptionResult(
    boolean accepted,
    boolean requiresClarification,
    DomainType domain,
    IntentType intent,
    List<String> banks,
    List<Integer> years,
    List<String> metrics,
    OutputFormat outputFormat,
    RiskLevel riskLevel,
    List<String> missingFields,
    double confidence,
    String reason,
    String responseMessage)
    implements VersionedContract {
  public PerceptionResult {
    banks = banks == null ? List.of() : List.copyOf(banks);
    years = years == null ? List.of() : List.copyOf(years);
    metrics = metrics == null ? List.of() : List.copyOf(metrics);
    missingFields = missingFields == null ? List.of() : List.copyOf(missingFields);
  }
}
