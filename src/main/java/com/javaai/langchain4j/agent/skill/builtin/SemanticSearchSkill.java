/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill.builtin;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.knowledge.evidence.HybridKnowledgeRetriever;
import com.javaai.langchain4j.knowledge.evidence.KnowledgeEvidence;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class SemanticSearchSkill implements AgentSkill {
  private final HybridKnowledgeRetriever retriever;

  public SemanticSearchSkill(HybridKnowledgeRetriever retriever) {
    this.retriever = retriever;
  }

  public String id() {
    return "knowledge.semantic.search";
  }

  public String description() {
    return "优先从Neo4j知识图谱召回相关年报证据，图谱无结果时才使用向量降级检索";
  }

  public TaskType taskType() {
    return TaskType.SEMANTIC_SEARCH;
  }

  public SkillResult execute(AtomicTask task, SkillContext context) {
    try {
      var result =
          retriever.searchDetailed(
              context.userId(),
              context.userMessage(),
              8,
              MetricQuery.from(context.userMessage(), task.input()));
      List<String> evidence = result.evidence().stream().map(KnowledgeEvidence::text).toList();
      return SkillResult.success(
          "语义检索返回 " + evidence.size() + " 条证据",
          Map.of(
              "count",
              evidence.size(),
              "graphUnavailable",
              result.graphFailed(),
              "vectorUnavailable",
              result.vectorFailed()),
          evidence);
    } catch (Exception exception) {
      return SkillResult.failure(exception.getMessage(), true);
    }
  }
}
