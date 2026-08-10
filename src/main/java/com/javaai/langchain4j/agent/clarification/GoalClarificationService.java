package com.javaai.langchain4j.agent.clarification;

import com.javaai.langchain4j.agent.perception.ResolvedConversationGoal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class GoalClarificationService {
  private static final Map<String, String> LABELS =
      Map.of(
          "banks", "银行",
          "bank", "银行",
          "years", "年份或报告期",
          "year", "年份或报告期",
          "metrics", "指标",
          "metric", "指标",
          "comparisonTargets", "比较对象",
          "intent", "分析目标");

  public String message(ResolvedConversationGoal goal, String metricClarification) {
    List<String> details = new ArrayList<>();
    if (goal != null) {
      details.addAll(goal.ambiguities());
      goal.missingFields().stream()
          .map(value -> LABELS.getOrDefault(value, value))
          .map(value -> "请补充" + value)
          .forEach(details::add);
    }
    if (metricClarification != null && !metricClarification.isBlank()) {
      details.add(metricClarification.trim());
    }
    List<String> unique = details.stream().filter(v -> !v.isBlank()).distinct().toList();
    if (unique.isEmpty()) return "为了准确处理这个问题，请补充你希望查询的银行、年份或指标。";
    return "我还需要确认一点：" + String.join("；", unique) + "。";
  }
}
