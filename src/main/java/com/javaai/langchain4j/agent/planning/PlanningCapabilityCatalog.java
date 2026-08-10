/** 文件职责：维护对应能力的注册、发现和元数据目录。 */
package com.javaai.langchain4j.agent.planning;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class PlanningCapabilityCatalog {

  private final Map<TaskType, String> skillByTaskType = new EnumMap<>(TaskType.class);
  private final Map<TaskType, PlanningCapability> planningCapabilities =
      new EnumMap<>(TaskType.class);

  public PlanningCapabilityCatalog() {
    skillByTaskType.put(TaskType.DOCUMENT_LOCATE, "knowledge.document.locate");
    skillByTaskType.put(TaskType.GRAPH_QUERY, "knowledge.graph.query");
    skillByTaskType.put(TaskType.SEMANTIC_SEARCH, "knowledge.semantic.search");
    skillByTaskType.put(TaskType.METRIC_EXTRACT, "finance.metric.extract");
    skillByTaskType.put(TaskType.METRIC_VALIDATE, "finance.metric.validate");
    skillByTaskType.put(TaskType.METRIC_CALCULATE, "finance.metric.calculate");
    // BANK_COMPARE also covers cross-sectional comparisons and qualitative trend analysis.
    // The average-growth workflow requires at least two periods per series, so using it as the
    // default makes valid one-period comparisons fail with "No series has two comparable periods".
    skillByTaskType.put(TaskType.BANK_COMPARE, "finance.bank.compare");
    skillByTaskType.put(TaskType.RISK_SUMMARIZE, "finance.risk.summarize");
    skillByTaskType.put(TaskType.DOCUMENT_SUMMARIZE, "knowledge.document.summarize");
    skillByTaskType.put(TaskType.CITATION_VALIDATE, "evidence.validate");
    skillByTaskType.put(TaskType.ANSWER_GENERATE, "response.generate");

    capability(TaskType.DOCUMENT_LOCATE, false, true, false, 2, List.of(), List.of());
    capability(
        TaskType.GRAPH_QUERY,
        true,
        true,
        false,
        2,
        List.of("banks", "years", "metricCodes", "metricNames"),
        List.of("source traceability"));
    capability(
        TaskType.SEMANTIC_SEARCH,
        true,
        true,
        false,
        4,
        List.of("banks", "years", "metricCodes", "metricNames"),
        List.of());
    capability(TaskType.METRIC_EXTRACT, true, true, false, 3, List.of("banks", "years"), List.of());
    capability(
        TaskType.METRIC_VALIDATE,
        true,
        false,
        true,
        1,
        List.of("banks", "years", "metricCodes"),
        List.of("non-empty", "year", "unit", "evidence presence"));
    capability(TaskType.METRIC_CALCULATE, true, true, false, 2, List.of("metricCodes"), List.of());
    capability(
        TaskType.BANK_COMPARE,
        true,
        false,
        true,
        1,
        List.of("banks", "years", "metricCodes"),
        List.of());
    capability(TaskType.RISK_SUMMARIZE, true, false, true, 1, List.of("banks", "years"), List.of());
    capability(TaskType.DOCUMENT_SUMMARIZE, true, false, true, 1, List.of(), List.of());
    capability(TaskType.CITATION_VALIDATE, true, true, false, 2, List.of(), List.of("citation support"));
    capability(TaskType.ANSWER_GENERATE, false, false, true, 0, List.of(), List.of());
  }

  private void capability(
      TaskType type,
      boolean batchable,
      boolean producesNewInformation,
      boolean passThrough,
      int relativeCost,
      List<String> batchKeys,
      List<String> implicitChecks) {
    planningCapabilities.put(
        type,
        new PlanningCapability(
            type,
            skillByTaskType.get(type),
            batchable,
            producesNewInformation,
            passThrough,
            relativeCost,
            batchKeys,
            implicitChecks));
  }

  public String skillFor(TaskType taskType) {
    String skill = skillByTaskType.get(taskType);
    if (skill == null) throw new IllegalArgumentException("不支持的原子任务类型: " + taskType);
    return skill;
  }

  public Set<TaskType> supportedTaskTypes() {
    return Set.copyOf(skillByTaskType.keySet());
  }

  public Map<TaskType, String> capabilities() {
    return Map.copyOf(skillByTaskType);
  }

  public Map<TaskType, PlanningCapability> planningCapabilities() {
    return Map.copyOf(planningCapabilities);
  }

  public PlanningCapability capability(TaskType taskType) {
    PlanningCapability capability = planningCapabilities.get(taskType);
    if (capability == null) throw new IllegalArgumentException("不支持的原子任务类型: " + taskType);
    return capability;
  }
}
