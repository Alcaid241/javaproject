package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.dto.GraphEvidence;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;

/** Retrieves chat evidence exclusively from the LLM-Wiki graph space. */
@Service
public class KnowledgeGraphQueryService {
  private final Neo4jClient neo4j;

  public KnowledgeGraphQueryService(Neo4jClient neo4j) { this.neo4j = neo4j; }

  public List<GraphEvidence> search(Long userId, String question, int limit) {
    if (question == null || question.isBlank()) return List.of();
    Collection<Map<String,Object>> rows = neo4j.query("""
        MATCH (d:LlmWikiDocument)-[:PUBLISHED_BY]->(b:LlmWikiBank)
        MATCH (d)-[:FOR_PERIOD]->(p:LlmWikiReportingPeriod)
        MATCH (d)-[:CONTAINS_FACT]->(f:LlmWikiExtractedFact)<-[:HAS_VALUE]-(m:LlmWikiMetric)
        WHERE toLower($question) CONTAINS toLower(b.name)
           OR toLower($question) CONTAINS toLower(m.name)
           OR toLower($question) CONTAINS toLower(coalesce(f.sourceMetricName,''))
           OR toLower($question) CONTAINS toLower(toString(p.year))
        RETURN b.name AS sourceName,'BANK' AS sourceType,'HAS_VALUE' AS relationType,
               m.name+'='+f.value+coalesce(f.unit,'') AS targetName,'METRIC_VALUE' AS targetType,
               coalesce(f.evidence,'') AS evidence,coalesce(d.fileName,'') AS documentName,
               '报告年度：'+toString(p.year)+'\n统计口径：'+coalesce(f.scope,'')+
               '\n原文指标：'+coalesce(f.sourceMetricName,m.name) AS chunkText
        LIMIT $resultLimit
        """).bind(question.trim()).to("question")
        .bind(Math.max(1, Math.min(limit * 2, 24))).to("resultLimit").fetch().all();
    return rows.stream().map(this::toEvidence).distinct().limit(limit).toList();
  }

  private GraphEvidence toEvidence(Map<String,Object> row) {
    return new GraphEvidence(text(row.get("sourceName")),text(row.get("sourceType")),
        text(row.get("relationType")),text(row.get("targetName")),text(row.get("targetType")),
        text(row.get("evidence")),text(row.get("documentName")),text(row.get("chunkText")));
  }
  private String text(Object value) { return value == null ? "" : String.valueOf(value); }
}
