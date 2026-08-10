/** 文件职责：定义关系数据库持久化实体及字段映射。 */
package com.javaai.langchain4j.agent.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("agent_execution")
public class AgentExecutionEntity {
  @TableId private String id;

  @TableField("conversation_id")
  private Long conversationId;

  @TableField("user_id")
  private Long userId;

  @TableField("user_message")
  private String userMessage;

  private String status;

  @TableField("current_step")
  private String currentStep;

  @TableField("total_steps")
  private Integer totalSteps;

  @TableField("completed_steps")
  private Integer completedSteps;

  @TableField("plan_json")
  private String planJson;

  @TableField("observations_json")
  private String observationsJson;

  @TableField("error_message")
  private String errorMessage;

  @TableField("final_answer")
  private String finalAnswer;

  @TableField("created_at")
  private LocalDateTime createdAt;

  @TableField("updated_at")
  private LocalDateTime updatedAt;

  @TableField("completed_at")
  private LocalDateTime completedAt;

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public Long getConversationId() {
    return conversationId;
  }

  public void setConversationId(Long conversationId) {
    this.conversationId = conversationId;
  }

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public String getUserMessage() {
    return userMessage;
  }

  public void setUserMessage(String userMessage) {
    this.userMessage = userMessage;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getCurrentStep() {
    return currentStep;
  }

  public void setCurrentStep(String currentStep) {
    this.currentStep = currentStep;
  }

  public Integer getTotalSteps() {
    return totalSteps;
  }

  public void setTotalSteps(Integer totalSteps) {
    this.totalSteps = totalSteps;
  }

  public Integer getCompletedSteps() {
    return completedSteps;
  }

  public void setCompletedSteps(Integer completedSteps) {
    this.completedSteps = completedSteps;
  }

  public String getPlanJson() {
    return planJson;
  }

  public void setPlanJson(String planJson) {
    this.planJson = planJson;
  }

  public String getObservationsJson() {
    return observationsJson;
  }

  public void setObservationsJson(String observationsJson) {
    this.observationsJson = observationsJson;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public void setErrorMessage(String errorMessage) {
    this.errorMessage = errorMessage;
  }

  public String getFinalAnswer() {
    return finalAnswer;
  }

  public void setFinalAnswer(String finalAnswer) {
    this.finalAnswer = finalAnswer;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }

  public LocalDateTime getCompletedAt() {
    return completedAt;
  }

  public void setCompletedAt(LocalDateTime completedAt) {
    this.completedAt = completedAt;
  }
}
