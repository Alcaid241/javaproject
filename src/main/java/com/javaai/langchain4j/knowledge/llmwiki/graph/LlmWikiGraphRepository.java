package com.javaai.langchain4j.knowledge.llmwiki.graph;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractedFact;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Repository;

/** Neo4j boundary for the isolated LLM-Wiki graph label space. */
@Repository
public class LlmWikiGraphRepository {
  private final Neo4jClient neo4j;
  private final AtomicBoolean schemaReady = new AtomicBoolean();

  public LlmWikiGraphRepository(Neo4jClient neo4j) { this.neo4j = neo4j; }

  public GraphStats replaceDocument(
      KnowledgeDocumentTask task, List<LlmWikiExtractedFact> facts,
      String skillHash, String requirementsHash) {
    ensureSchema();
    String documentId = task.getId().toString();
    deleteDocument(documentId);
    neo4j.query("""
        MERGE (d:LlmWikiDocument {id:$id})
        SET d.fileName=$fileName,d.userId=$userId,d.contentType=$contentType,d.size=$size,
            d.skillHash=$skillHash,d.requirementsHash=$requirementsHash,d.updatedAt=datetime()
        """)
        .bind(documentId).to("id").bind(task.getFileName()).to("fileName")
        .bind(task.getUserId()).to("userId").bind(task.getContentType()).to("contentType")
        .bind(task.getSize()).to("size").bind(skillHash).to("skillHash")
        .bind(requirementsHash).to("requirementsHash").run();
    for (LlmWikiExtractedFact fact : facts) mergeFact(documentId, fact, requirementsHash);
    return stats(documentId);
  }

  private void mergeFact(String documentId, LlmWikiExtractedFact fact, String requirementsHash) {
    String bankId = stable("bank:" + fact.bank());
    String periodId = stable("period:" + fact.reportYear());
    String metricId = stable("metric:" + fact.metricCode());
    String factId = stable(String.join(":", "fact", documentId, fact.metricCode(),
        String.valueOf(fact.reportYear()), fact.scope(), fact.value(), fact.unit()));
    neo4j.query("""
        MATCH (d:LlmWikiDocument {id:$documentId})
        MERGE (b:LlmWikiBank {id:$bankId}) SET b.name=$bank
        MERGE (p:LlmWikiReportingPeriod {id:$periodId}) SET p.year=$year
        MERGE (m:LlmWikiMetric {id:$metricId}) SET m.code=$metricCode,m.name=$canonicalName
        MERGE (f:LlmWikiExtractedFact {id:$factId})
        SET f.value=$value,f.unit=$unit,f.sourceMetricName=$metricName,f.scope=$scope,f.page=$page,f.evidence=$evidence,
            f.status=$status,f.requirementsHash=$requirementsHash,f.sourceDocumentId=$documentId,
            f.updatedAt=datetime()
        MERGE (d)-[:PUBLISHED_BY]->(b)
        MERGE (d)-[:FOR_PERIOD]->(p)
        MERGE (d)-[:CONTAINS_FACT]->(f)
        MERGE (m)-[:HAS_VALUE]->(f)
        """)
        .bind(documentId).to("documentId").bind(bankId).to("bankId")
        .bind(value(fact.bank())).to("bank").bind(periodId).to("periodId")
        .bind(fact.reportYear() == null ? 0 : fact.reportYear()).to("year")
        .bind(metricId).to("metricId").bind(fact.metricCode()).to("metricCode")
        .bind(fact.canonicalName()).to("canonicalName").bind(fact.metricName()).to("metricName")
        .bind(factId).to("factId").bind(fact.value()).to("value")
        .bind(value(fact.unit())).to("unit").bind(value(fact.scope())).to("scope")
        .bind(fact.page()).to("page").bind(fact.evidence()).to("evidence")
        .bind(fact.status()).to("status").bind(requirementsHash).to("requirementsHash").run();
  }

  public void deleteDocument(String documentId) {
    neo4j.query("""
        OPTIONAL MATCH (d:LlmWikiDocument {id:$id})-[:CONTAINS_FACT]->(f:LlmWikiExtractedFact)
        WITH d,collect(f) AS facts
        FOREACH (fact IN facts | DETACH DELETE fact)
        FOREACH (_ IN CASE WHEN d IS NULL THEN [] ELSE [1] END | DETACH DELETE d)
        WITH 1 AS ignored
        OPTIONAL MATCH (n)
        WHERE (n:LlmWikiBank OR n:LlmWikiReportingPeriod OR n:LlmWikiMetric) AND NOT (n)--()
        DETACH DELETE n
        """).bind(documentId).to("id").run();
  }

  private void ensureSchema() {
    if (!schemaReady.compareAndSet(false, true)) return;
    try {
      for (String query : List.of(
          "CREATE CONSTRAINT llm_wiki_document_id IF NOT EXISTS FOR (n:LlmWikiDocument) REQUIRE n.id IS UNIQUE",
          "CREATE CONSTRAINT llm_wiki_bank_id IF NOT EXISTS FOR (n:LlmWikiBank) REQUIRE n.id IS UNIQUE",
          "CREATE CONSTRAINT llm_wiki_period_id IF NOT EXISTS FOR (n:LlmWikiReportingPeriod) REQUIRE n.id IS UNIQUE",
          "CREATE CONSTRAINT llm_wiki_metric_id IF NOT EXISTS FOR (n:LlmWikiMetric) REQUIRE n.id IS UNIQUE",
          "CREATE CONSTRAINT llm_wiki_fact_id IF NOT EXISTS FOR (n:LlmWikiExtractedFact) REQUIRE n.id IS UNIQUE")) {
        neo4j.query(query).run();
      }
    } catch (RuntimeException error) {
      schemaReady.set(false);
      throw error;
    }
  }

  public GraphStats stats(String documentId) {
    return neo4j.query("""
        MATCH (d:LlmWikiDocument {id:$id})
        OPTIONAL MATCH (d)-[:CONTAINS_FACT]->(f:LlmWikiExtractedFact)
        WITH d,count(DISTINCT f) AS facts
        OPTIONAL MATCH (d)-[r]->()
        RETURN facts,count(DISTINCT r) AS relations
        """).bind(documentId).to("id").fetch().one()
        .map(row -> new GraphStats(number(row.get("facts")), number(row.get("relations"))))
        .orElse(new GraphStats(0, 0));
  }

  private int number(Object value) { return value instanceof Number n ? n.intValue() : 0; }
  private String value(String value) { return value == null ? "" : value.trim(); }
  private String stable(String value) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
        .digest(value.getBytes(StandardCharsets.UTF_8))); }
    catch (Exception error) { throw new IllegalStateException("无法生成LLM-Wiki图谱标识", error); }
  }
  public record GraphStats(int facts, int relations) {}
}
