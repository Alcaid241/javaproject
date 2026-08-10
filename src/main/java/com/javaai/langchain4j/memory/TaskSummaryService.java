/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.agent.orchestrator.AgentExecutionResult;
import com.javaai.langchain4j.agent.perception.PerceptionResult;
import com.javaai.langchain4j.agent.planning.ExecutionPlan;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class TaskSummaryService {
  private final ContextBudgetManager budget;

  public TaskSummaryService(ContextBudgetManager budget) {
    this.budget = budget;
  }

  public ConversationSummary merge(
      ConversationSummary previous,
      Long conversationId,
      Long userId,
      String goal,
      PerceptionResult perception,
      MetricNormalizationResult metrics,
      ExecutionPlan plan,
      AgentExecutionResult execution) {
    // Full evidence stays in the knowledge store and per-request retrieval result, never Redis
    // memory.
    List<String> evidence = List.of();
    List<String> completed =
        execution.observations().entrySet().stream()
            .filter(entry -> entry.getValue().success())
            .map(Map.Entry::getKey)
            .toList();
    Set<String> completedSet = Set.copyOf(completed);
    List<String> pending =
        plan.steps().stream()
            .map(step -> step.id())
            .filter(id -> !completedSet.contains(id))
            .toList();
    List<String> confirmed =
        execution.observations().values().stream()
            .filter(result -> result.success() && result.summary() != null)
            .map(result -> result.summary())
            .distinct()
            .limit(12)
            .toList();
    ConversationSummary summary =
        new ConversationSummary(
            conversationId,
            userId,
            goal,
            merge(previous == null ? List.of() : previous.banks(), perception.banks(), 10),
            merge(previous == null ? List.of() : previous.years(), perception.years(), 10),
            merge(previous == null ? List.of() : previous.metrics(), perception.metrics(), 20),
            confirmed,
            evidence,
            completed,
            pending,
            perception.outputFormat().name(),
            0,
            LocalDateTime.now());
    int tokens = budget.estimateTokens(render(summary));
    return new ConversationSummary(
        summary.conversationId(),
        summary.userId(),
        summary.userGoal(),
        summary.banks(),
        summary.years(),
        summary.metrics(),
        summary.confirmedData(),
        summary.evidenceReferences(),
        summary.completedSteps(),
        summary.pendingSteps(),
        summary.outputPreference(),
        tokens,
        summary.updatedAt());
  }

  public String render(ConversationSummary value) {
    if (value == null) return "当前没有已保存的任务上下文。";
    return "用户目标："
        + value.userGoal()
        + "\n银行："
        + value.banks()
        + "\n年份："
        + value.years()
        + "\n指标："
        + value.metrics()
        + "\n已确认数据："
        + value.confirmedData()
        + "\n已完成步骤："
        + value.completedSteps()
        + "\n待执行步骤："
        + value.pendingSteps()
        + "\n输出偏好："
        + value.outputPreference();
  }

  private String truncate(String value) {
    return value.length() > 800 ? value.substring(0, 800) + "…" : value;
  }

  private <T> List<T> merge(List<T> first, List<T> second, int limit) {
    LinkedHashSet<T> values = new LinkedHashSet<>(first);
    values.addAll(second);
    return values.stream().limit(limit).toList();
  }
}
