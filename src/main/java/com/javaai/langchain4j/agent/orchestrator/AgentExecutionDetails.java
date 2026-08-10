/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.orchestrator;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.List;

public record AgentExecutionDetails(
    String id,
    Long conversationId,
    String status,
    String currentStep,
    int totalSteps,
    int completedSteps,
    JsonNode plan,
    JsonNode observations,
    String error,
    String finalAnswer,
    LocalDateTime createdAt,
    LocalDateTime completedAt,
    List<Step> steps) {
  public record Step(
      String stepId,
      String taskType,
      String skillId,
      String status,
      int attempt,
      JsonNode output,
      String error,
      LocalDateTime startedAt,
      LocalDateTime completedAt) {}
}
