/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.agent.orchestrator;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.entity.AgentExecutionEntity;
import com.javaai.langchain4j.agent.entity.AgentStepExecutionEntity;
import com.javaai.langchain4j.agent.mapper.AgentExecutionMapper;
import com.javaai.langchain4j.agent.mapper.AgentStepExecutionMapper;
import org.springframework.stereotype.Service;

@Service
public class AgentExecutionQueryService {
  private final AgentExecutionMapper executionMapper;
  private final AgentStepExecutionMapper stepMapper;
  private final ObjectMapper objectMapper;

  public AgentExecutionQueryService(
      AgentExecutionMapper executionMapper,
      AgentStepExecutionMapper stepMapper,
      ObjectMapper objectMapper) {
    this.executionMapper = executionMapper;
    this.stepMapper = stepMapper;
    this.objectMapper = objectMapper;
  }

  public AgentExecutionDetails requireOwned(String executionId, Long userId) {
    AgentExecutionEntity execution =
        executionMapper.selectOne(
            new LambdaQueryWrapper<AgentExecutionEntity>()
                .eq(AgentExecutionEntity::getId, executionId)
                .eq(AgentExecutionEntity::getUserId, userId));
    if (execution == null) throw new IllegalArgumentException("Agent执行记录不存在");
    var steps =
        stepMapper
            .selectList(
                new LambdaQueryWrapper<AgentStepExecutionEntity>()
                    .eq(AgentStepExecutionEntity::getExecutionId, executionId)
                    .orderByAsc(AgentStepExecutionEntity::getId))
            .stream()
            .map(
                step ->
                    new AgentExecutionDetails.Step(
                        step.getStepId(),
                        step.getTaskType(),
                        step.getSkillId(),
                        step.getStatus(),
                        step.getAttempt(),
                        json(step.getOutputJson()),
                        step.getErrorMessage(),
                        step.getStartedAt(),
                        step.getCompletedAt()))
            .toList();
    return new AgentExecutionDetails(
        execution.getId(),
        execution.getConversationId(),
        execution.getStatus(),
        execution.getCurrentStep(),
        value(execution.getTotalSteps()),
        value(execution.getCompletedSteps()),
        json(execution.getPlanJson()),
        json(execution.getObservationsJson()),
        execution.getErrorMessage(),
        execution.getFinalAnswer(),
        execution.getCreatedAt(),
        execution.getCompletedAt(),
        steps);
  }

  private JsonNode json(String value) {
    if (value == null || value.isBlank()) return null;
    try {
      return objectMapper.readTree(value);
    } catch (Exception exception) {
      return objectMapper.getNodeFactory().textNode(value);
    }
  }

  private int value(Integer value) {
    return value == null ? 0 : value;
  }
}
