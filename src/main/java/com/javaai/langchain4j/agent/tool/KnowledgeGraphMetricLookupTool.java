package com.javaai.langchain4j.agent.tool;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import com.javaai.langchain4j.knowledge.repository.BankMetricSeriesRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Deterministic Neo4j tool for exact bank/year/metric lookup. It never calls an LLM. */
@Component
public class KnowledgeGraphMetricLookupTool implements AgentTool {
  private final BankMetricSeriesRepository repository;

  public KnowledgeGraphMetricLookupTool(BankMetricSeriesRepository repository) {
    this.repository = repository;
  }

  public String id() {
    return "neo4j.metric.lookup";
  }

  public String description() {
    return "按银行、年度、指标代码从Neo4j知识图谱精确查询指标值";
  }

  public List<BankMetricPoint> lookup(Long userId, MetricQuery query) {
    if (query == null || !query.isExact()) return List.of();
    return repository.find(userId, query.banks(), query.years(), query.metricCodes());
  }

  @Override
  public SkillResult execute(AtomicTask task, SkillContext context) {
    List<BankMetricPoint> points =
        lookup(context.userId(), MetricQuery.from(context.userMessage(), task.input()));
    return SkillResult.success(
        "Neo4j指标精确查询返回 " + points.size() + " 条结果",
        Map.of("points", points, "count", points.size(), "source", "NEO4J"),
        points.stream()
            .map(point -> point.bank() + point.year() + "年" + point.metricName() + "=" + point.value() + point.unit())
            .toList());
  }
}
