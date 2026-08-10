/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.memory;

import java.time.LocalDateTime;
import java.util.List;

public record ConversationSummary(
    Long conversationId,
    Long userId,
    String userGoal,
    List<String> banks,
    List<Integer> years,
    List<String> metrics,
    List<String> confirmedData,
    List<String> evidenceReferences,
    List<String> completedSteps,
    List<String> pendingSteps,
    String outputPreference,
    int estimatedTokens,
    LocalDateTime updatedAt) {
  public ConversationSummary {
    banks = safe(banks);
    years = safe(years);
    metrics = safe(metrics);
    confirmedData = safe(confirmedData);
    evidenceReferences = safe(evidenceReferences);
    completedSteps = safe(completedSteps);
    pendingSteps = safe(pendingSteps);
  }

  private static <T> List<T> safe(List<T> value) {
    return value == null ? List.of() : List.copyOf(value);
  }
}
