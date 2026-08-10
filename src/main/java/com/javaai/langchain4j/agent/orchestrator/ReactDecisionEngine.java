/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.orchestrator;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.SkillRegistry;
import com.javaai.langchain4j.agent.skill.SkillResult;
import org.springframework.stereotype.Component;

@Component
public class ReactDecisionEngine {
  private final SkillRegistry skills;

  public ReactDecisionEngine(SkillRegistry skills) {
    this.skills = skills;
  }

  public ReactDecision decide(AtomicTask task, SkillResult observation) {
    if (observation.success()) {
      return ReactDecision.of(
          task.type() == TaskType.ANSWER_GENERATE ? ReactAction.FINISH : ReactAction.CONTINUE,
          "Acceptance criteria satisfied");
    }
    if (task.type() == TaskType.GRAPH_QUERY && skills.contains("knowledge.semantic.search")) {
      return new ReactDecision(
          ReactAction.RETRY_ALTERNATE,
          "Graph retrieval failed; switch to semantic evidence retrieval",
          TaskType.SEMANTIC_SEARCH,
          "knowledge.semantic.search");
    }
    if (task.type() == TaskType.SEMANTIC_SEARCH && skills.contains("knowledge.graph.query")) {
      return new ReactDecision(
          ReactAction.RETRY_ALTERNATE,
          "Semantic retrieval failed; switch to structured graph retrieval",
          TaskType.GRAPH_QUERY,
          "knowledge.graph.query");
    }
    return ReactDecision.of(
        task.required() ? ReactAction.STOP : ReactAction.CONTINUE,
        task.required() ? "Required atomic task failed" : "Optional atomic task failed");
  }
}
