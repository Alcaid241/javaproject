/** 文件职责：安全删除共享可视化知识图谱中选中的节点。 */
package com.javaai.langchain4j.knowledge.service;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

@Service
public class KnowledgeGraphNodeDeletionService {
  private final Neo4jClient neo4j;
  private final KnowledgeDocumentService documents;
  private final String visibleSpace;

  public KnowledgeGraphNodeDeletionService(Neo4jClient neo4j, KnowledgeDocumentService documents,
      @Value("${knowledge.graph.visible-space:llm-wiki}") String visibleSpace) {
    this.neo4j = neo4j;
    this.documents = documents;
    this.visibleSpace = visibleSpace;
  }

  public void delete(Long userId, String visualizationId, String type) {
    if (visualizationId == null || visualizationId.isBlank())
      throw new IllegalArgumentException("节点标识不能为空");
    String normalizedType = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
    if ("DOCUMENT".equals(normalizedType)) {
      documents.delete(UUID.fromString(strip(visualizationId, "document:")), userId);
      return;
    }

    String nodeId = persistentId(visualizationId, normalizedType);
    String cypher = queryFor(normalizedType);
    long deleted =
        neo4j
            .query(cypher)
            .bind(nodeId)
            .to("nodeId")
            .fetch()
            .one()
            .map(row -> number(row, "deleted"))
            .orElse(0L);
    if (deleted == 0) throw new IllegalArgumentException("节点不存在");
  }

  private String queryFor(String type) {
    if ("llm-wiki".equals(visibleSpace)) return llmWikiQueryFor(type);
    return switch (type) {
      case "BANK" -> deleteById("Bank");
      case "REPORTING_PERIOD" -> deleteById("ReportingPeriod");
      case "METRIC_VALUE" -> deleteById("MetricValue");
      // Metric 是全局指标字典节点；删除其全部指标事实，但保留由目录维护的定义节点。
      case "METRIC" ->
          """
          MATCH (metric:Metric {code: $nodeId})
          MATCH (value:MetricValue)-[:OF_METRIC]->(metric)
          WITH collect(value) AS nodes
          FOREACH (node IN nodes | DETACH DELETE node)
          RETURN size(nodes) AS deleted
          """;
      default -> throw new IllegalArgumentException("不允许删除此类型的节点: " + type);
    };
  }

  private String llmWikiQueryFor(String type) {
    return switch (type) {
      case "BANK" -> deleteById("LlmWikiBank");
      case "REPORTING_PERIOD" -> deleteById("LlmWikiReportingPeriod");
      case "METRIC_VALUE" -> deleteById("LlmWikiExtractedFact");
      case "METRIC" ->
          """
          MATCH (metric:LlmWikiMetric {id: $nodeId})
          OPTIONAL MATCH (fact:LlmWikiExtractedFact)-[:OF_METRIC]->(metric)
          WITH metric,collect(fact) AS facts
          FOREACH (fact IN facts | DETACH DELETE fact)
          DETACH DELETE metric
          RETURN size(facts)+1 AS deleted
          """;
      default -> throw new IllegalArgumentException("不允许删除此类型的节点: " + type);
    };
  }

  private String deleteById(String label) {
    return ("""
        MATCH (node:%s {id: $nodeId})
        WITH collect(node) AS nodes
        FOREACH (node IN nodes | DETACH DELETE node)
        RETURN size(nodes) AS deleted
        """).formatted(label);
  }

  private String persistentId(String id, String type) {
    return switch (type) {
      case "BANK" -> strip(id, "bank:");
      case "REPORTING_PERIOD" -> strip(id, "period:");
      case "METRIC" -> strip(id, "metric:");
      case "METRIC_VALUE" -> strip(id, "metric-value:");
      default -> id;
    };
  }

  private String strip(String value, String prefix) {
    if (!value.startsWith(prefix) || value.length() == prefix.length())
      throw new IllegalArgumentException("无效的节点标识");
    return value.substring(prefix.length());
  }

  private long number(Map<String, Object> row, String key) {
    Object value = row.get(key);
    return value instanceof Number number ? number.longValue() : 0L;
  }
}
