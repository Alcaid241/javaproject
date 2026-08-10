/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill;

import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.tool.AgentTool;

public interface AgentSkill extends AgentTool {
  TaskType taskType();

  default SkillManifest manifest() {
    return new SkillManifest(
        id(),
        version(),
        description(),
        java.util.List.of(),
        java.util.List.of("execute"),
        java.util.List.of(),
        descriptor().inputSchema(),
        descriptor().outputSchema());
  }
}
