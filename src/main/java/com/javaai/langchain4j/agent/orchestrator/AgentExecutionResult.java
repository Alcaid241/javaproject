/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.orchestrator;

import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.contract.VersionedContract;
import java.util.Map;

public record AgentExecutionResult(
    String executionId,
    ExecutionStatus status,
    int completedSteps,
    int totalSteps,
    Map<String, SkillResult> observations,
    String error)
    implements VersionedContract {
  public AgentExecutionResult {
    observations = observations == null ? Map.of() : Map.copyOf(observations);
  }
}
