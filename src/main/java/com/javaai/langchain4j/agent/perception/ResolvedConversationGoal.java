package com.javaai.langchain4j.agent.perception;

import com.javaai.langchain4j.contract.VersionedContract;
import java.util.List;
import java.util.Map;

/** 当前轮结合上下文后形成的完整业务目标；规划层暂通过 perception 兼容视图消费。 */
public record ResolvedConversationGoal(
    String currentRequest,
    DomainType domain,
    IntentType intent,
    List<String> banks,
    List<Integer> years,
    List<String> metrics,
    List<String> comparisonTargets,
    List<String> analysisDimensions,
    OutputFormat outputFormat,
    GoalResolutionStatus status,
    List<String> ambiguities,
    List<String> missingFields,
    double confidence,
    Map<String, SlotResolution> slotResolutions,
    PerceptionResult perception)
    implements VersionedContract {
  public ResolvedConversationGoal {
    currentRequest = currentRequest == null ? "" : currentRequest;
    banks = banks == null ? List.of() : List.copyOf(banks);
    years = years == null ? List.of() : List.copyOf(years);
    metrics = metrics == null ? List.of() : List.copyOf(metrics);
    comparisonTargets = comparisonTargets == null ? List.of() : List.copyOf(comparisonTargets);
    analysisDimensions = analysisDimensions == null ? List.of() : List.copyOf(analysisDimensions);
    ambiguities = ambiguities == null ? List.of() : List.copyOf(ambiguities);
    missingFields = missingFields == null ? List.of() : List.copyOf(missingFields);
    slotResolutions = slotResolutions == null ? Map.of() : Map.copyOf(slotResolutions);
  }
}
