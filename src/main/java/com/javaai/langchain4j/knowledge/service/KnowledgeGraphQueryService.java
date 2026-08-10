/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.dto.GraphEvidence;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;

/**
 * 从 Neo4j 中检索与用户问题相关的可引用证据。
 *
 * <p>检索按银行指标和年报文档分块逐级降级。知识文档与图谱是全局共享资源，userId
 * 仅保留在调用签名中用于审计，不参与图谱过滤。
 */
@Service
public class KnowledgeGraphQueryService {

  private final Neo4jClient neo4jClient;

  public KnowledgeGraphQueryService(Neo4jClient neo4jClient) {
    this.neo4jClient = neo4jClient;
  }

  public List<GraphEvidence> search(Long userId, String question, int limit) {
    if (question == null || question.isBlank()) {
      return List.of();
    }

    Collection<Map<String, Object>> rows = bankMetricEvidence(question, limit);

    // A document can be uploaded successfully even when entity extraction is
    // sparse. Falling back to its chunks prevents an existing document from
    // becoming invisible to chat.
    if (rows.isEmpty()) {
      rows = matchingDocumentChunks(question, limit);
    }

    return rows.stream().map(this::toEvidence).distinct().limit(limit).toList();
  }

  private Collection<Map<String, Object>> bankMetricEvidence(String question, int limit) {
    return neo4jClient
        .query(
            """
MATCH (bank:Bank)-[:PUBLISHED]->(document:KnowledgeDocument)
WHERE toLower($question) CONTAINS toLower(bank.name)
MATCH (document)-[:REPORTS]->(value:MetricValue)-[:OF_METRIC]->(metric:Metric)
OPTIONAL MATCH (value)-[:SUPPORTED_BY]->(chunk:KnowledgeChunk)
RETURN bank.name AS sourceName,
       'BANK' AS sourceType,
       'REPORTS' AS relationType,
       metric.name AS targetName,
       'METRIC' AS targetType,
       coalesce(value.evidence, value.rawValue, '') AS evidence,
       coalesce(document.fileName, '') AS documentName,
       coalesce(chunk.text, '') AS chunkText
LIMIT $resultLimit
""")
        .bind(question.trim())
        .to("question")
        .bind(Math.max(1, Math.min(limit * 2, 16)))
        .to("resultLimit")
        .fetch()
        .all();
  }

  private Collection<Map<String, Object>> matchingDocumentChunks(String question, int limit) {
    return neo4jClient
        .query(
            """
MATCH (document:KnowledgeDocument)-[:CONTAINS]->(chunk:KnowledgeChunk)
WHERE toLower($question) CONTAINS toLower(document.fileName)
   OR toLower($question) CONTAINS toLower(replace(document.fileName, '.pdf', ''))
   OR any(term IN $terms WHERE size(term) >= 2 AND toLower(chunk.text) CONTAINS toLower(term))
RETURN document.fileName AS sourceName,
       'ANNUAL_REPORT_DOCUMENT' AS sourceType,
       '' AS relationType,
       '' AS targetName,
       '' AS targetType,
       '' AS evidence,
       document.fileName AS documentName,
       chunk.text AS chunkText
ORDER BY chunk.chunkIndex ASC
LIMIT $resultLimit
""")
        .bind(question.trim())
        .to("question")
        .bind(searchTerms(question))
        .to("terms")
        .bind(Math.max(1, Math.min(limit * 2, 16)))
        .to("resultLimit")
        .fetch()
        .all();
  }

  private List<String> searchTerms(String question) {
    return java.util.Arrays.stream(question.split("[\\s，。！？、,.!?：:；;（）()]+"))
        .map(String::trim)
        .filter(value -> value.length() >= 2)
        .filter(value -> !List.of("请问", "一下", "相关", "文档", "资料", "内容", "分析", "介绍").contains(value))
        .limit(12)
        .toList();
  }

  private GraphEvidence toEvidence(Map<String, Object> row) {
    return new GraphEvidence(
        text(row.get("sourceName")),
        text(row.get("sourceType")),
        text(row.get("relationType")),
        text(row.get("targetName")),
        text(row.get("targetType")),
        text(row.get("evidence")),
        text(row.get("documentName")),
        text(row.get("chunkText")));
  }

  private String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }
}
