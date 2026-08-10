/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.knowledge.repository;

import com.javaai.langchain4j.knowledge.metric.BankMetricDefinition;
import com.javaai.langchain4j.knowledge.model.ExtractedMetricValue;
import com.javaai.langchain4j.knowledge.model.RecalledMetricValue;
import com.javaai.langchain4j.knowledge.annualreport.ValidatedMetricCandidate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Repository;

@Repository
public class KnowledgeGraphRepository {

  private final Neo4jClient neo4jClient;
  private final AtomicBoolean schemaReady = new AtomicBoolean();

  public KnowledgeGraphRepository(Neo4jClient neo4jClient) {
    this.neo4jClient = neo4jClient;
  }

  public void mergeDocument(
      String documentId, Long userId, String fileName, String contentType, long size) {
    ensureSchema();
    neo4jClient
        .query(
            """
            MERGE (d:KnowledgeDocument {id: $documentId})
            ON CREATE SET d.createdAt = datetime()
            SET d.userId = $userId,
                d.fileName = $fileName,
                d.contentType = $contentType,
                d.size = $size,
                d.updatedAt = datetime()
            SET d.extractionRuleVersion = 'bank-analysis-v2'
            """)
        .bind(documentId)
        .to("documentId")
        .bind(userId)
        .to("userId")
        .bind(fileName)
        .to("fileName")
        .bind(contentType == null ? "application/octet-stream" : contentType)
        .to("contentType")
        .bind(size)
        .to("size")
        .run();
  }

  public List<PersistedDocument> listDocuments(Long userId) {
    return neo4jClient
        .query(
            """
            MATCH (d:KnowledgeDocument)
            OPTIONAL MATCH (d)-[:CONTAINS]->(c:KnowledgeChunk)
            OPTIONAL MATCH (d)-[:REPORTS]->(e:MetricValue)
            WITH d, count(DISTINCT c) AS chunks, count(DISTINCT e) AS entities
            OPTIONAL MATCH ()-[r]->()
            WHERE r.sourceDocumentId = d.id
            WITH d, chunks, entities, count(DISTINCT r) AS relations
            RETURN d.id AS id,
                   d.fileName AS fileName,
                   d.userId AS uploaderUserId,
                   d.contentType AS contentType,
                   d.size AS size,
                   chunks,
                   entities,
                   relations
            ORDER BY d.updatedAt DESC
            """)
        .fetchAs(PersistedDocument.class)
        .mappedBy(
            (typeSystem, record) ->
                new PersistedDocument(
                    UUID.fromString(record.get("id").asString()),
                    record.get("uploaderUserId").isNull()
                        ? null
                        : record.get("uploaderUserId").asLong(),
                    record.get("fileName").asString(),
                    record.get("contentType").asString("application/octet-stream"),
                    record.get("size").asLong(0),
                    record.get("chunks").asInt(0),
                    record.get("entities").asInt(0),
                    record.get("relations").asInt(0)))
        .all()
        .stream()
        .toList();
  }

  /** 优先复用已经解析过的同名原文档，避免查询补全产生重复文档节点。 */
  public Optional<String> findDocumentId(Long userId, String fileName) {
    return neo4jClient
        .query(
            """
            MATCH (d:KnowledgeDocument)
            WHERE d.fileName = $fileName OR d.fileName STARTS WITH $fileName + '.'
            RETURN d.id AS id
            ORDER BY d.updatedAt DESC
            LIMIT 1
            """)
        .bind(fileName)
        .to("fileName")
        .fetchAs(String.class)
        .mappedBy((typeSystem, record) -> record.get("id").asString())
        .one();
  }

  public record PersistedDocument(
      UUID id,
      Long userId,
      String fileName,
      String contentType,
      long size,
      int chunks,
      int entities,
      int relations) {}

  public DocumentStats documentStats(String documentId) {
    return neo4jClient
        .query(
            """
            MATCH (d:KnowledgeDocument {id: $documentId})
            OPTIONAL MATCH (d)-[:CONTAINS]->(c:KnowledgeChunk)
            OPTIONAL MATCH (d)-[:REPORTS]->(e:MetricValue)
            WITH d, count(DISTINCT c) AS chunks, count(DISTINCT e) AS entities
            OPTIONAL MATCH ()-[r]->()
            WHERE r.sourceDocumentId = d.id
            RETURN chunks, entities, count(DISTINCT r) AS relations
            """)
        .bind(documentId)
        .to("documentId")
        .fetchAs(DocumentStats.class)
        .mappedBy(
            (typeSystem, record) ->
                new DocumentStats(
                    record.get("chunks").asInt(0),
                    record.get("entities").asInt(0),
                    record.get("relations").asInt(0)))
        .one()
        .orElse(new DocumentStats(0, 0, 0));
  }

  public record DocumentStats(int chunks, int entities, int relations) {}

  /** 返回当前图谱中可用于历史向量重建的切片数量。 */
  public long countVectorMigrationChunks() {
    return neo4jClient
        .query(
            """
            MATCH (:KnowledgeDocument)-[:CONTAINS]->(c:KnowledgeChunk)
            WHERE c.text IS NOT NULL AND trim(c.text) <> ''
            RETURN count(c) AS total
            """)
        .fetchAs(Long.class)
        .mappedBy((typeSystem, record) -> record.get("total").asLong(0))
        .one()
        .orElse(0L);
  }

  /** 按稳定顺序分页读取文档名称和原文切片，供 Pinecone 历史数据重建。 */
  public List<VectorMigrationChunk> listVectorMigrationChunks(int offset, int limit) {
    return neo4jClient
        .query(
            """
            MATCH (d:KnowledgeDocument)-[:CONTAINS]->(c:KnowledgeChunk)
            WHERE c.text IS NOT NULL AND trim(c.text) <> ''
            RETURN d.fileName AS documentName,
                   c.id AS chunkId,
                   c.text AS text
            ORDER BY d.id, c.chunkIndex, c.id
            SKIP $offset
            LIMIT $limit
            """)
        .bind(Math.max(0, offset))
        .to("offset")
        .bind(Math.max(1, limit))
        .to("limit")
        .fetchAs(VectorMigrationChunk.class)
        .mappedBy(
            (typeSystem, record) ->
                new VectorMigrationChunk(
                    record.get("documentName").asString(""),
                    record.get("chunkId").asString(""),
                    record.get("text").asString("")))
        .all()
        .stream()
        .toList();
  }

  public record VectorMigrationChunk(String documentName, String chunkId, String text) {}

  /** 将指标字典同步为独立定义节点；定义节点不依赖任何文档或数值事实。 */
  public int synchronizeMetricCatalog(
      List<BankMetricDefinition> definitions, String catalogVersion) {
    ensureSchema();
    List<Map<String, Object>> rows = new ArrayList<>();
    for (BankMetricDefinition definition : definitions) {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("code", definition.code());
      row.put("name", definition.canonicalName());
      row.put("unit", orEmpty(definition.unit()));
      row.put("formula", orEmpty(definition.formula()));
      row.put("scopeDescription", orEmpty(definition.scopeDescription()));
      row.put("aliases", definition.aliases() == null ? List.of() : definition.aliases());
      rows.add(row);
    }
    return neo4jClient
        .query(
            """
            UNWIND $definitions AS definition
            MERGE (m:Metric {code: definition.code})
            ON CREATE SET m.createdAt = datetime()
            SET m.name = definition.name,
                m.unit = definition.unit,
                m.formula = definition.formula,
                m.scopeDescription = definition.scopeDescription,
                m.aliases = definition.aliases,
                m.catalogManaged = true,
                m.catalogVersion = $catalogVersion,
                m.updatedAt = datetime()
            RETURN count(m) AS synchronized
            """)
        .bind(rows)
        .to("definitions")
        .bind(catalogVersion)
        .to("catalogVersion")
        .fetchAs(Integer.class)
        .mappedBy((typeSystem, record) -> record.get("synchronized").asInt(0))
        .one()
        .orElse(0);
  }

  public void mergeChunk(String documentId, String chunkId, int index, String text) {
    neo4jClient
        .query(
            """
            MATCH (d:KnowledgeDocument {id: $documentId})
            MERGE (c:KnowledgeChunk {id: $chunkId})
            SET c.chunkIndex = $chunkIndex,
                c.text = $text
            MERGE (d)-[:CONTAINS]->(c)
            """)
        .bind(documentId)
        .to("documentId")
        .bind(chunkId)
        .to("chunkId")
        .bind(index)
        .to("chunkIndex")
        .bind(text)
        .to("text")
        .run();
  }

  public void mergeValidatedBankMetric(
      String bankId,
      String periodId,
      String valueId,
      ExtractedMetricValue value,
      BankMetricDefinition metric,
      ValidatedMetricCandidate candidate,
      Long userId,
      String documentId,
      String chunkId) {
    if (candidate == null || candidate.status() != ValidatedMetricCandidate.Status.VALID) {
      throw new IllegalArgumentException("只有VALID指标候选允许写入MetricValue");
    }
    var normalized =
        com.javaai.langchain4j.knowledge.metric.MetricValueUnitNormalizer.normalize(
            candidate.normalizedValue(), candidate.normalizedUnit());
    neo4jClient
        .query(
            """
                MATCH (d:KnowledgeDocument {id: $documentId})
                SET d:AnnualReport
                WITH d
                MATCH (c:KnowledgeChunk {id: $chunkId})
            MERGE (b:Bank {id: $bankId})
            SET b.name = $bankName, b.userId = $userId
            MERGE (p:ReportingPeriod {id: $periodId})
            SET p.year = $reportYear, p.userId = $userId
            MERGE (m:Metric {code: $metricCode})
            SET m.name = $metricName, m.unit = $metricUnit,
                m.formula = $formula, m.scopeDescription = $scopeDescription
            MERGE (v:MetricValue {id: $valueId})
            SET v.rawValue = $rawValue,
                v.rawUnit = $rawUnit,
                v.numericValue = CASE WHEN $hasNumericValue THEN $numericValue ELSE null END,
                v.unit = $valueUnit, v.scope = $scope, v.evidence = $evidence,
                v.valueType = $valueType, v.qualifier = $qualifier,
                v.periodType = $periodType, v.bindingStatus = $bindingStatus,
                v.validationStatus = 'VALID',
                v.completionOrigin = 'DOCUMENT_EXTRACTION',
                v.confidence = $confidence, v.userId = $userId,
                v.documentId = $documentId, v.chunkId = $chunkId,
                v.updatedAt = datetime()
            MERGE (b)-[:PUBLISHED]->(d)
            MERGE (d)-[:FOR_PERIOD]->(p)
            MERGE (d)-[:REPORTS]->(v)
            MERGE (v)-[:OF_METRIC]->(m)
            MERGE (v)-[:SUPPORTED_BY]->(c)
            """)
        .bind(documentId)
        .to("documentId")
        .bind(chunkId)
        .to("chunkId")
        .bind(bankId)
        .to("bankId")
        .bind(value.bankName())
        .to("bankName")
        .bind(periodId)
        .to("periodId")
        .bind(value.reportYear())
        .to("reportYear")
        .bind(metric.code())
        .to("metricCode")
        .bind(metric.canonicalName())
        .to("metricName")
        .bind(orEmpty(metric.unit()))
        .to("metricUnit")
        .bind(orEmpty(metric.formula()))
        .to("formula")
        .bind(orEmpty(metric.scopeDescription()))
        .to("scopeDescription")
        .bind(valueId)
        .to("valueId")
        .bind(candidate.rawValue())
        .to("rawValue")
        .bind(orEmpty(candidate.rawUnit()))
        .to("rawUnit")
        .bind(normalized.value() != null)
        .to("hasNumericValue")
        .bind(normalized.value() == null ? 0D : normalized.value().doubleValue())
        .to("numericValue")
        .bind(orEmpty(normalized.unit()))
        .to("valueUnit")
        .bind(orEmpty(candidate.scope()))
        .to("scope")
        .bind(orEmpty(candidate.evidence()))
        .to("evidence")
        .bind(orEmpty(candidate.valueType()))
        .to("valueType")
        .bind(orEmpty(candidate.qualifier()))
        .to("qualifier")
        .bind(orEmpty(candidate.periodType()))
        .to("periodType")
        .bind(orEmpty(candidate.bindingStatus()))
        .to("bindingStatus")
        .bind(confidence(value.confidence()))
        .to("confidence")
        .bind(userId)
        .to("userId")
        .run();
  }

  /** 将查询召回得到的指标值幂等写入图谱。valueId 按文档、银行、年度和指标生成，因此重复查询只会更新证据， 不会创建重复的 MetricValue。 */
  public void mergeRecalledBankMetric(
      String documentId,
      String bankId,
      String periodId,
      String valueId,
      RecalledMetricValue value,
      BankMetricDefinition metric,
      Long userId) {
    mergeRecalledBankMetric(
        documentId,
        bankId,
        periodId,
        valueId,
        value,
        metric,
        userId,
        "AUTO_CONFIRMED",
        "QUERY_VECTOR_RECALL");
  }

  /** 用户明确确认后写入候选，并保留区别于自动补全的审计状态。 */
  public void mergeUserConfirmedBankMetric(
      String documentId,
      String bankId,
      String periodId,
      String valueId,
      RecalledMetricValue value,
      BankMetricDefinition metric,
      Long userId) {
    mergeRecalledBankMetric(
        documentId,
        bankId,
        periodId,
        valueId,
        value,
        metric,
        userId,
        "CONFIRMED_BY_USER",
        "USER_CONFIRMED_VECTOR_RECALL");
  }

  private void mergeRecalledBankMetric(
      String documentId,
      String bankId,
      String periodId,
      String valueId,
      RecalledMetricValue value,
      BankMetricDefinition metric,
      Long userId,
      String validationStatus,
      String completionOrigin) {
    ensureSchema();
    neo4jClient
        .query(
            """
MERGE (d:KnowledgeDocument {id: $documentId})
ON CREATE SET d.createdAt = datetime(), d.contentType = 'application/octet-stream', d.size = 0
SET d:AnnualReport, d.userId = $userId, d.fileName = $documentName, d.updatedAt = datetime()
            MERGE (c:KnowledgeChunk {id: $vectorId})
            ON CREATE SET c.createdAt = datetime(), c.chunkIndex = -1, c.text = $evidence
            SET c.source = $source, c.documentName = $documentName,
                c.updatedAt = datetime(), c.completionOrigin = $completionOrigin
MERGE (d)-[:CONTAINS]->(c)
MERGE (b:Bank {id: $bankId})
SET b.name = $bankName, b.userId = $userId
MERGE (p:ReportingPeriod {id: $periodId})
SET p.year = $reportYear, p.userId = $userId
MERGE (m:Metric {code: $metricCode})
SET m.name = $metricName, m.unit = $metricUnit,
    m.formula = $formula, m.scopeDescription = $scopeDescription
WITH d, c, b, p, m
OPTIONAL MATCH (d)-[:REPORTS]->(previous:MetricValue)-[:OF_METRIC]->(m)
FOREACH (_ IN CASE
    WHEN $validationStatus = 'CONFIRMED_BY_USER' AND previous IS NOT NULL THEN [1]
    ELSE []
  END |
  SET previous.superseded = true,
      previous.supersededAt = datetime(),
      previous.supersededBy = $valueId
)
WITH DISTINCT d, c, b, p, m
MERGE (v:MetricValue {id: $valueId})
ON CREATE SET v.createdAt = datetime()
SET v.rawValue = $rawValue, v.numericValue = $numericValue,
    v.unit = $valueUnit, v.scope = $scope, v.evidence = $evidence,
    v.validationStatus = $validationStatus,
    v.source = $source, v.documentName = $documentName,
    v.vectorId = $vectorId, v.vectorScore = $vectorScore,
    v.confidence = $vectorScore, v.userId = $userId,
    v.documentId = $documentId, v.chunkId = $vectorId,
    v.completionOrigin = $completionOrigin,
    v.superseded = false, v.supersededAt = null, v.supersededBy = null,
    v.updatedAt = datetime()
MERGE (b)-[:PUBLISHED]->(d)
MERGE (d)-[:FOR_PERIOD]->(p)
MERGE (d)-[:REPORTS]->(v)
MERGE (v)-[:OF_METRIC]->(m)
MERGE (v)-[:SUPPORTED_BY]->(c)
""")
        .bind(documentId)
        .to("documentId")
        .bind(orEmpty(value.documentName()))
        .to("documentName")
        .bind(value.vectorId())
        .to("vectorId")
        .bind(orEmpty(value.source()))
        .to("source")
        .bind(orEmpty(value.evidence()))
        .to("evidence")
        .bind(bankId)
        .to("bankId")
        .bind(value.bankName())
        .to("bankName")
        .bind(periodId)
        .to("periodId")
        .bind(value.reportYear())
        .to("reportYear")
        .bind(metric.code())
        .to("metricCode")
        .bind(metric.canonicalName())
        .to("metricName")
        .bind(orEmpty(metric.unit()))
        .to("metricUnit")
        .bind(orEmpty(metric.formula()))
        .to("formula")
        .bind(orEmpty(metric.scopeDescription()))
        .to("scopeDescription")
        .bind(valueId)
        .to("valueId")
        .bind(value.rawValue())
        .to("rawValue")
        .bind(value.numericValue())
        .to("numericValue")
        .bind(orEmpty(value.unit()))
        .to("valueUnit")
        .bind(orEmpty(value.scope()))
        .to("scope")
        .bind(value.vectorScore())
        .to("vectorScore")
        .bind(userId)
        .to("userId")
        .bind(validationStatus)
        .to("validationStatus")
        .bind(completionOrigin)
        .to("completionOrigin")
        .run();
  }

  /** 写入后确认数值、指标、文档和证据切片之间的完整关系链均已建立。 */
  public boolean metricValueExists(String valueId) {
    return neo4jClient
        .query(
            """
            MATCH (d:KnowledgeDocument)-[:REPORTS]->(v:MetricValue {id: $valueId})
            MATCH (v)-[:OF_METRIC]->(:Metric)
            MATCH (v)-[:SUPPORTED_BY]->(:KnowledgeChunk)
            WHERE v.numericValue IS NOT NULL
              AND v.validationStatus IN ['VALID', 'AUTO_CONFIRMED', 'CONFIRMED_BY_USER']
            RETURN count(v) > 0 AS exists
            """)
        .bind(valueId)
        .to("valueId")
        .fetchAs(Boolean.class)
        .mappedBy((typeSystem, record) -> record.get("exists").asBoolean(false))
        .one()
        .orElse(false);
  }

  public void deleteDocument(String documentId) {
    neo4jClient
        .query(
            """
            MATCH (v:MetricValue {documentId: $documentId})
            DETACH DELETE v
            """)
        .bind(documentId)
        .to("documentId")
        .run();

    neo4jClient
        .query(
            """
            MATCH ()-[r]->()
            WHERE r.sourceDocumentId = $documentId
            DELETE r
            """)
        .bind(documentId)
        .to("documentId")
        .run();

    neo4jClient
        .query(
            """
            MATCH (d:KnowledgeDocument {id: $documentId})
            OPTIONAL MATCH (d)-[:CONTAINS]->(c:KnowledgeChunk)
            DETACH DELETE d, c
            """)
        .bind(documentId)
        .to("documentId")
        .run();

    neo4jClient
        .query(
            """
            MATCH (n)
            WHERE (n:Bank OR n:ReportingPeriod OR (n:Metric AND coalesce(n.catalogManaged, false) = false))
              AND NOT EXISTS { MATCH (n)--() }
            DELETE n
            """)
        .run();
  }

  private double confidence(Double value) {
    if (value == null) return 0.5;
    return Math.max(0, Math.min(value, 1));
  }

  private String orEmpty(String value) {
    return value == null ? "" : value;
  }

  private void ensureSchema() {
    if (schemaReady.get()) return;
    synchronized (schemaReady) {
      if (schemaReady.get()) return;
      neo4jClient
          .query(
              """
              CREATE CONSTRAINT knowledge_document_id IF NOT EXISTS
              FOR (d:KnowledgeDocument) REQUIRE d.id IS UNIQUE
              """)
          .run();
      neo4jClient
          .query(
              """
              CREATE CONSTRAINT knowledge_chunk_id IF NOT EXISTS
              FOR (c:KnowledgeChunk) REQUIRE c.id IS UNIQUE
              """)
          .run();
      neo4jClient
          .query(
              """
              CREATE CONSTRAINT bank_id IF NOT EXISTS
              FOR (b:Bank) REQUIRE b.id IS UNIQUE
              """)
          .run();
      neo4jClient
          .query(
              """
              CREATE CONSTRAINT reporting_period_id IF NOT EXISTS
              FOR (p:ReportingPeriod) REQUIRE p.id IS UNIQUE
              """)
          .run();
      neo4jClient
          .query(
              """
              CREATE CONSTRAINT metric_code IF NOT EXISTS
              FOR (m:Metric) REQUIRE m.code IS UNIQUE
              """)
          .run();
      neo4jClient
          .query(
              """
              CREATE CONSTRAINT metric_value_id IF NOT EXISTS
              FOR (v:MetricValue) REQUIRE v.id IS UNIQUE
              """)
          .run();
      schemaReady.set(true);
    }
  }
}
