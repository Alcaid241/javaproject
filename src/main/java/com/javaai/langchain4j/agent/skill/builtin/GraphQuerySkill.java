/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill.builtin;

import com.javaai.langchain4j.agent.observability.AgentAuditService;
import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.knowledge.evidence.HybridKnowledgeRetriever;
import com.javaai.langchain4j.knowledge.evidence.KnowledgeEvidence;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class GraphQuerySkill implements AgentSkill {
  private final HybridKnowledgeRetriever retriever;
  private final AgentAuditService audit;
  private final ProfessionalMetricQuerySkill metricQuerySkill;

  @Autowired
  public GraphQuerySkill(
      HybridKnowledgeRetriever retriever,
      AgentAuditService audit,
      ProfessionalMetricQuerySkill metricQuerySkill) {
    this.retriever = retriever;
    this.audit = audit;
    this.metricQuerySkill = metricQuerySkill;
  }

  /** Compatibility constructor for focused retrieval tests. */
  public GraphQuerySkill(HybridKnowledgeRetriever retriever, AgentAuditService audit) {
    this.retriever = retriever;
    this.audit = audit;
    this.metricQuerySkill = null;
  }

  public String id() {
    return "knowledge.graph.query";
  }

  public String description() {
    return "查询Neo4j知识图谱证据，只有图谱无结果或不可用时才使用向量降级检索";
  }

  public TaskType taskType() {
    return TaskType.GRAPH_QUERY;
  }

  public SkillResult execute(AtomicTask task, SkillContext context) {
    MetricQuery metricQuery = MetricQuery.from(context.userMessage(), task.input());
    if (metricQuerySkill != null && metricQuery.isExact()) {
      return metricQuerySkill.execute(task, context);
    }
    long started = System.nanoTime();
    HybridKnowledgeRetriever.RetrievalResult retrieval =
        retriever.searchDetailed(
            context.userId(),
            context.userMessage(),
            12,
            metricQuery);
    List<KnowledgeEvidence> results = retrieval.evidence();
    audit.retrieval(
        context.executionId(),
        context.userId(),
        context.userMessage(),
        results.stream().map(item -> item.source().name()).distinct().toList(),
        results.size(),
        java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
        retrieval.graphFailed());
    if (results.isEmpty() && retrieval.graphFailed()) {
      return SkillResult.failure("Neo4j connection failed，且向量库没有可用的降级证据", true);
    }
    List<String> evidence = results.stream().map(KnowledgeEvidence::toContextText).toList();
    boolean knowledgeGraphUpdated =
        results.stream()
            .anyMatch(item -> "COMPLETED".equals(item.metadata().get("graph_completion")));
    boolean hasUncertainCandidates =
        results.stream()
            .anyMatch(item -> "UNCERTAIN".equals(item.metadata().get("candidate_status")));
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("count", results.size());
    data.put("sources", results.stream().map(item -> item.source().name()).distinct().toList());
    data.put("knowledgeGraphUpdated", knowledgeGraphUpdated);
    data.put("hasUncertainCandidates", hasUncertainCandidates);
    data.put("uncertainCandidates", uncertainCandidates(results));
    String summary;
    if (results.isEmpty()) {
      summary = "未找到满足目标银行、年度和指标的图谱或高置信度向量证据";
    } else if (knowledgeGraphUpdated) {
      summary = "向量召回目标指标并已增量补全知识图谱，共 " + results.size() + " 条证据";
    } else if (hasUncertainCandidates) {
      summary =
          "知识图谱未命中，向量库返回 "
              + results.size()
              + " 条不确定指标候选；已保留指标、数值、单位、置信度及不确定原因，等待用户判断";
    } else if (results.stream().allMatch(item -> item.source() == com.javaai.langchain4j.knowledge.evidence.EvidenceSource.NEO4J)) {
      summary = "知识图谱检索返回 " + results.size() + " 条证据";
    } else {
      summary = "知识图谱未命中，向量降级检索返回 " + results.size() + " 条证据";
    }
    return SkillResult.success(
        summary,
        data,
        evidence);
  }

  /**
   * 将待确认候选作为结构化数据交给响应层，避免最终回答模型遗漏确认信息。
   */
  private List<Map<String, Object>> uncertainCandidates(List<KnowledgeEvidence> results) {
    List<Map<String, Object>> candidates = new ArrayList<>();
    for (KnowledgeEvidence evidence : results) {
      if (!"UNCERTAIN".equals(evidence.metadata().get("candidate_status"))) continue;
      Map<String, Object> candidate = new LinkedHashMap<>();
      candidate.put("candidateId", evidence.metadata().getOrDefault("vector_id", evidence.id()));
      candidate.put("bank", evidence.metadata().getOrDefault("bank", ""));
      candidate.put("year", evidence.metadata().getOrDefault("year", ""));
      candidate.put("metricCode", evidence.metadata().getOrDefault("metric_code", ""));
      candidate.put("metricName", evidence.metadata().getOrDefault("metric_name", ""));
      candidate.put("rawValue", evidence.metadata().getOrDefault("raw_value", ""));
      candidate.put("numericValue", evidence.metadata().getOrDefault("numeric_value", ""));
      candidate.put("unit", evidence.metadata().getOrDefault("unit", ""));
      candidate.put("scope", evidence.metadata().getOrDefault("scope", ""));
      candidate.put("confidence", evidence.metadata().getOrDefault("vector_score", evidence.score()));
      candidate.put("reason", evidence.metadata().getOrDefault("uncertainty_reason", ""));
      candidate.put("documentName", evidence.documentName());
      candidate.put("source", evidence.metadata().getOrDefault("source", ""));
      candidate.put("evidence", evidence.metadata().getOrDefault("evidence", ""));
      candidates.add(Map.copyOf(candidate));
    }
    return List.copyOf(candidates);
  }
}
