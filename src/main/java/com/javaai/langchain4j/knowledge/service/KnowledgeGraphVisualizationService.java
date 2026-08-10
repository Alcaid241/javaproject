/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeGraphVisualizationService {

  private final Neo4jClient neo4jClient;

  public KnowledgeGraphVisualizationService(Neo4jClient neo4jClient) {
    this.neo4jClient = neo4jClient;
  }

  public KnowledgeGraphVisualizationResponse getGraph(Long userId, UUID documentId) {
    String selectedDocumentId = documentId == null ? "" : documentId.toString();
    Map<String, KnowledgeGraphVisualizationResponse.Node> nodes = new LinkedHashMap<>();
    Map<String, KnowledgeGraphVisualizationResponse.Edge> edges = new LinkedHashMap<>();

    appendMetricGraph(userId, selectedDocumentId, nodes, edges);

    List<KnowledgeGraphVisualizationResponse.Node> nodeList = new ArrayList<>(nodes.values());
    List<KnowledgeGraphVisualizationResponse.Edge> edgeList = new ArrayList<>(edges.values());
    int documentCount =
        (int) nodeList.stream().filter(node -> "DOCUMENT".equals(node.type())).count();
    int entityCount = nodeList.size() - documentCount;
    int relationCount =
        (int) edgeList.stream().filter(edge -> !"MENTIONS".equals(edge.type())).count();

    return new KnowledgeGraphVisualizationResponse(
        nodeList, edgeList, documentCount, entityCount, relationCount);
  }

  private void appendMetricGraph(
      Long userId,
      String selectedDocumentId,
      Map<String, KnowledgeGraphVisualizationResponse.Node> nodes,
      Map<String, KnowledgeGraphVisualizationResponse.Edge> edges) {
    Collection<Map<String, Object>> metricRows =
        neo4jClient
            .query(
                """
MATCH (bank:Bank)-[:PUBLISHED]->(document:KnowledgeDocument)
WHERE $documentId = '' OR document.id = $documentId
MATCH (document)-[:FOR_PERIOD]->(period:ReportingPeriod)
MATCH (document)-[:REPORTS]->(value:MetricValue)-[:OF_METRIC]->(metric:Metric)
RETURN document.id AS documentId, document.fileName AS documentName,
       bank.id AS bankId, bank.name AS bankName,
       period.id AS periodId, period.year AS reportYear,
	       metric.code AS metricCode, metric.name AS metricName,
	       value.id AS valueId, value.rawValue AS rawValue,
	       coalesce(value.rawUnit, '') AS rawUnit,
	       value.numericValue AS numericValue,
       coalesce(value.unit, metric.unit, '') AS unit,
       coalesce(value.scope, '') AS scope,
       coalesce(value.evidence, '') AS evidence,
       coalesce(value.source, '') AS source,
       coalesce(value.vectorScore, value.confidence, 0) AS vectorScore,
       coalesce(value.completionOrigin, 'DOCUMENT_EXTRACTION') AS completionOrigin
LIMIT 240
""")
            .bind(selectedDocumentId)
            .to("documentId")
            .fetch()
            .all();

    for (Map<String, Object> row : metricRows) {
      String documentId = "document:" + text(row.get("documentId"));
      String documentName = text(row.get("documentName"));
      String bankId = "bank:" + text(row.get("bankId"));
      String periodId = "period:" + text(row.get("periodId"));
      String metricId = "metric:" + text(row.get("metricCode"));
      String valueId = "metric-value:" + text(row.get("valueId"));
      String metricName = text(row.get("metricName"));
      String rawValue = text(row.get("rawValue"));
      String rawUnit = text(row.get("rawUnit"));
      String unit = text(row.get("unit"));
      String standardValue = numberText(row.get("numericValue")) + unit;
      String displayValue =
          rawValue.isBlank()
              ? standardValue
              : rawUnit.isBlank() || rawValue.endsWith(rawUnit) ? rawValue : rawValue + rawUnit;

      nodes.putIfAbsent(
          documentId,
          new KnowledgeGraphVisualizationResponse.Node(
              documentId, documentName, "DOCUMENT", "知识来源文档", documentName));
      nodes.putIfAbsent(
          bankId,
          new KnowledgeGraphVisualizationResponse.Node(
              bankId, text(row.get("bankName")), "BANK", "年报披露银行", documentName));
      nodes.putIfAbsent(
          periodId,
          new KnowledgeGraphVisualizationResponse.Node(
              periodId,
              text(row.get("reportYear")) + "年",
              "REPORTING_PERIOD",
              "报告年度",
              documentName));
      nodes.putIfAbsent(
          metricId,
          new KnowledgeGraphVisualizationResponse.Node(
              metricId, metricName, "METRIC", "指标代码：" + text(row.get("metricCode")), documentName));
      nodes.put(
          valueId,
          new KnowledgeGraphVisualizationResponse.Node(
              valueId,
              metricName + "：" + displayValue,
              "METRIC_VALUE",
              "具体指标数值及其原文证据",
              documentName,
              metricProperties(row, displayValue)));

      putEdge(edges, bankId, documentId, "PUBLISHED", "该银行发布此年报", documentName);
      putEdge(edges, documentId, periodId, "FOR_PERIOD", "年报所属报告年度", documentName);
      putEdge(edges, documentId, valueId, "REPORTS", text(row.get("evidence")), documentName);
      putEdge(edges, valueId, metricId, "OF_METRIC", "该数值对应此指标", documentName);
    }
  }

  private Map<String, Object> metricProperties(Map<String, Object> row, String displayValue) {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put("指标代码", text(row.get("metricCode")));
    properties.put("指标名称", text(row.get("metricName")));
    properties.put("数值", displayValue);
    properties.put("原始单位", text(row.get("rawUnit")));
    properties.put("标准值", numberText(row.get("numericValue")) + text(row.get("unit")));
    properties.put("标准单位", text(row.get("unit")));
    properties.put("统计口径", text(row.get("scope")));
    properties.put("证据来源", text(row.get("source")));
    properties.put("原文证据", text(row.get("evidence")));
    properties.put("向量分数", row.get("vectorScore") == null ? 0 : row.get("vectorScore"));
    properties.put("补全方式", text(row.get("completionOrigin")));
    return properties;
  }

  private void putEdge(
      Map<String, KnowledgeGraphVisualizationResponse.Edge> edges,
      String source,
      String target,
      String type,
      String evidence,
      String documentName) {
    String id = source + ":" + type + ":" + target;
    edges.putIfAbsent(
        id,
        new KnowledgeGraphVisualizationResponse.Edge(
            id, source, target, type, evidence, documentName));
  }

  private String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }

  private String numberText(Object value) {
    if (value == null) return "";
    try {
      return new java.math.BigDecimal(String.valueOf(value)).stripTrailingZeros().toPlainString();
    } catch (NumberFormatException ignored) {
      return String.valueOf(value);
    }
  }
}
