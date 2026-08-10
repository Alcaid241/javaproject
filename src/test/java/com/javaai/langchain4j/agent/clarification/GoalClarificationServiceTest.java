package com.javaai.langchain4j.agent.clarification;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.javaai.langchain4j.agent.perception.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GoalClarificationServiceTest {
  private final GoalClarificationService service = new GoalClarificationService();

  @Test
  void asksOnlyForMissingAndAmbiguousGoalInformation() {
    PerceptionResult perception =
        new PerceptionResult(
            true, true, DomainType.BANK_ANNUAL_REPORT, IntentType.METRIC_QUERY,
            List.of(), List.of(2024), List.of("净利润"), OutputFormat.DEFAULT,
            RiskLevel.NORMAL, List.of("banks"), 0.7, "missing bank", null);
    ResolvedConversationGoal goal =
        new ResolvedConversationGoal(
            "查一下净利润", perception.domain(), perception.intent(), perception.banks(),
            perception.years(), perception.metrics(), List.of(), List.of(), perception.outputFormat(),
            GoalResolutionStatus.NEEDS_CLARIFICATION, List.of("需要确认查询主体"),
            perception.missingFields(), perception.confidence(), Map.of(), perception);

    String message = service.message(goal, null);

    assertTrue(message.contains("需要确认查询主体"));
    assertTrue(message.contains("请补充银行"));
  }

  @Test
  void includesMetricDictionaryClarification() {
    String message = service.message(null, "请选择净利润或归母净利润");

    assertTrue(message.contains("请选择净利润或归母净利润"));
  }
}
