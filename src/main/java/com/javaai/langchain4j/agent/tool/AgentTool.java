/** 文件职责：定义或实现可被 Agent/MCP 调用的工具能力。 */
package com.javaai.langchain4j.agent.tool;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.contract.ToolDescriptor;
import java.util.Map;

/** Unified execution contract used by all Agent skills and external tools. */
public interface AgentTool {
  String id();

  String description();

  default String version() {
    return "1.0.0";
  }

  default String category() {
    return id().contains(".") ? id().substring(0, id().indexOf('.')) : "general";
  }

  default ToolDescriptor descriptor() {
    return new ToolDescriptor(
        id(),
        version(),
        category(),
        description(),
        Map.of("type", "object"),
        Map.of("type", "object"),
        false);
  }

  SkillResult execute(AtomicTask task, SkillContext context);
}
