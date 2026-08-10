/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.agent.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.entity.AgentExecutionEntity;
import com.javaai.langchain4j.agent.entity.AgentStepExecutionEntity;
import com.javaai.langchain4j.agent.mapper.AgentExecutionMapper;
import com.javaai.langchain4j.agent.mapper.AgentStepExecutionMapper;
import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.ExecutionPlan;
import com.javaai.langchain4j.agent.planning.TaskStatus;
import com.javaai.langchain4j.agent.skill.SkillResult;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class AgentExecutionStore {

  private final AgentExecutionMapper executionMapper;
  private final AgentStepExecutionMapper stepMapper;
  private final ObjectMapper objectMapper;

  public AgentExecutionStore(
      AgentExecutionMapper executionMapper,
      AgentStepExecutionMapper stepMapper,
      ObjectMapper objectMapper) {
    this.executionMapper = executionMapper;
    this.stepMapper = stepMapper;
    this.objectMapper = objectMapper;
  }

  public void create(
      String executionId,
      Long conversationId,
      Long userId,
      String userMessage,
      ExecutionPlan plan) {
    AgentExecutionEntity entity = new AgentExecutionEntity();
    entity.setId(executionId);
    entity.setConversationId(conversationId);
    entity.setUserId(userId);
    entity.setUserMessage(userMessage);
    entity.setStatus(ExecutionStatus.CREATED.name());
    entity.setTotalSteps(plan.steps().size());
    entity.setCompletedSteps(0);
    entity.setPlanJson(json(plan));
    entity.setCreatedAt(LocalDateTime.now());
    entity.setUpdatedAt(LocalDateTime.now());
    executionMapper.insert(entity);
  }

  public boolean exists(String executionId) {
    return executionMapper.selectById(executionId) != null;
  }

  public void markRunning(String executionId, String stepId, int completedSteps) {
    AgentExecutionEntity entity = require(executionId);
    entity.setStatus(ExecutionStatus.RUNNING.name());
    entity.setCurrentStep(stepId);
    entity.setCompletedSteps(completedSteps);
    entity.setUpdatedAt(LocalDateTime.now());
    executionMapper.updateById(entity);
  }

  public long startStep(String executionId, AtomicTask task, int attempt) {
    AgentStepExecutionEntity entity = new AgentStepExecutionEntity();
    entity.setExecutionId(executionId);
    entity.setStepId(task.id());
    entity.setTaskType(task.type().name());
    entity.setSkillId(task.skillId());
    entity.setStatus(TaskStatus.RUNNING.name());
    entity.setAttempt(attempt);
    entity.setInputJson(json(task.input()));
    entity.setStartedAt(LocalDateTime.now());
    stepMapper.insert(entity);
    return entity.getId();
  }

  public void finishStep(long rowId, SkillResult result) {
    AgentStepExecutionEntity entity = stepMapper.selectById(rowId);
    entity.setStatus(result.success() ? TaskStatus.COMPLETED.name() : TaskStatus.FAILED.name());
    entity.setOutputJson(result.success() ? json(result) : null);
    entity.setErrorMessage(result.error());
    entity.setCompletedAt(LocalDateTime.now());
    stepMapper.updateById(entity);
  }

  public void finish(
      String executionId,
      ExecutionStatus status,
      int completedSteps,
      Map<String, SkillResult> observations,
      String error) {
    AgentExecutionEntity entity = require(executionId);
    entity.setStatus(status.name());
    entity.setCurrentStep(null);
    entity.setCompletedSteps(completedSteps);
    entity.setObservationsJson(json(observations));
    entity.setErrorMessage(error);
    entity.setUpdatedAt(LocalDateTime.now());
    entity.setCompletedAt(LocalDateTime.now());
    executionMapper.updateById(entity);
  }

  public void saveFinalAnswer(String executionId, String answer) {
    AgentExecutionEntity entity = require(executionId);
    entity.setFinalAnswer(answer);
    entity.setUpdatedAt(LocalDateTime.now());
    executionMapper.updateById(entity);
  }

  public void cancel(String executionId) {
    AgentExecutionEntity entity = require(executionId);
    entity.setStatus(ExecutionStatus.CANCELLED.name());
    entity.setCurrentStep(null);
    entity.setErrorMessage("任务已由用户取消");
    entity.setUpdatedAt(LocalDateTime.now());
    entity.setCompletedAt(LocalDateTime.now());
    executionMapper.updateById(entity);
  }

  public void failTask(String executionId, String error) {
    AgentExecutionEntity entity = require(executionId);
    entity.setStatus(ExecutionStatus.FAILED.name());
    entity.setCurrentStep(null);
    entity.setErrorMessage(error);
    entity.setUpdatedAt(LocalDateTime.now());
    entity.setCompletedAt(LocalDateTime.now());
    executionMapper.updateById(entity);
  }

  private AgentExecutionEntity require(String id) {
    AgentExecutionEntity entity = executionMapper.selectById(id);
    if (entity == null) throw new IllegalStateException("Agent执行记录不存在: " + id);
    return entity;
  }

  private String json(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception exception) {
      throw new IllegalStateException("Agent执行状态序列化失败", exception);
    }
  }
}
