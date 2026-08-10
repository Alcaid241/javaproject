package com.javaai.langchain4j.agent.planning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExecutionPlanOptimizerTest {
  private final ExecutionPlanOptimizer optimizer =
      new ExecutionPlanOptimizer(new PlanningCapabilityCatalog());

  @Test
  void batchesCompatibleSiblingCallsAndRemovesPassThroughAndLegacyAnswer() {
    ExecutionPlan plan =
        new ExecutionPlan(
            "plan-1",
            "compare",
            List.of(
                task("a", TaskType.GRAPH_QUERY, Map.of("banks", List.of("上海银行")), List.of()),
                task("b", TaskType.GRAPH_QUERY, Map.of("banks", List.of("平安银行")), List.of()),
                task("va", TaskType.METRIC_VALIDATE, Map.of(), List.of("a")),
                task("vb", TaskType.METRIC_VALIDATE, Map.of(), List.of("b")),
                task("compare", TaskType.BANK_COMPARE, Map.of(), List.of("va", "vb")),
                task("answer", TaskType.ANSWER_GENERATE, Map.of(), List.of("compare"))),
            "LLM_VALIDATED",
            LocalDateTime.now());

    ExecutionPlan optimized = optimizer.optimize(plan);

    assertEquals(1, optimized.steps().size());
    assertEquals(TaskType.GRAPH_QUERY, optimized.steps().get(0).type());
    assertEquals(List.of("上海银行", "平安银行"), optimized.steps().get(0).input().get("banks"));
    assertFalse(optimized.steps().stream().anyMatch(step -> step.type() == TaskType.ANSWER_GENERATE));
  }

  private AtomicTask task(
      String id, TaskType type, Map<String, Object> input, List<String> dependencies) {
    return new AtomicTask(
        id,
        type,
        type.name(),
        input,
        dependencies,
        new PlanningCapabilityCatalog().skillFor(type),
        0,
        true,
        "ok",
        TaskStatus.PENDING);
  }
}
