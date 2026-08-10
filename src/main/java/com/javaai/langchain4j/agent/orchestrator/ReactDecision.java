/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.orchestrator;

import com.javaai.langchain4j.agent.planning.TaskType;

public record ReactDecision(
    ReactAction action, String thought, TaskType alternateType, String alternateSkillId) {
  public static ReactDecision of(ReactAction action, String thought) {
    return new ReactDecision(action, thought, null, null);
  }
}
