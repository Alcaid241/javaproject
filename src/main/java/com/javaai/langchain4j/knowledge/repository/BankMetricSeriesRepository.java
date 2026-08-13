package com.javaai.langchain4j.knowledge.repository;

import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import java.util.*;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Repository;

/** Exact bank/year/metric lookup exclusively against the LLM-Wiki graph. */
@Repository
public class BankMetricSeriesRepository {
  private final Neo4jClient neo4j;
  public BankMetricSeriesRepository(Neo4jClient neo4j) { this.neo4j = neo4j; }

  public List<BankMetricPoint> find(Long userId,List<String> banks,List<Integer> years,List<String> metricCodes) {
    Collection<Map<String,Object>> rows = neo4j.query("""
        MATCH (d:LlmWikiDocument)-[:PUBLISHED_BY]->(b:LlmWikiBank)
        MATCH (d)-[:FOR_PERIOD]->(p:LlmWikiReportingPeriod)
        MATCH (d)-[:CONTAINS_FACT]->(f:LlmWikiExtractedFact)<-[:HAS_VALUE]-(m:LlmWikiMetric)
        WHERE f.value IS NOT NULL
          AND (size($banks)=0 OR replace(replace(b.name,'股份有限公司',''),'有限公司','') IN $banks)
          AND (size($years)=0 OR p.year IN $years)
          AND (size($metricCodes)=0 OR m.code IN $metricCodes)
        RETURN b.name AS bank,p.year AS year,m.code AS metricCode,m.name AS metricName,
               toFloat(replace(replace(f.value,',',''),'，','')) AS numericValue,
               coalesce(f.unit,'') AS unit,coalesce(f.evidence,'') AS evidence,
               coalesce(d.fileName,'') AS documentName,f.updatedAt AS updatedAt
        ORDER BY b.name,m.code,p.year,f.updatedAt DESC
        """).bind(banks == null ? List.of() : banks).to("banks")
        .bind(years == null ? List.of() : years).to("years")
        .bind(metricCodes == null ? List.of() : metricCodes).to("metricCodes").fetch().all();
    Map<String,BankMetricPoint> selected = new LinkedHashMap<>();
    for (Map<String,Object> row : rows) {
      Object number = row.get("numericValue");
      if (!(number instanceof Number)) continue;
      BankMetricPoint point = new BankMetricPoint(text(row.get("bank")),((Number)row.get("year")).intValue(),
          text(row.get("metricCode")),text(row.get("metricName")),((Number)number).doubleValue(),
          text(row.get("unit")),text(row.get("evidence")),text(row.get("documentName")));
      String bank = point.bank().replace("股份有限公司","").replace("有限公司","");
      String value = java.math.BigDecimal.valueOf(point.value()).stripTrailingZeros().toPlainString();
      selected.putIfAbsent(
          bank+'|'+point.year()+'|'+point.metricCode()+'|'+value+'|'+point.unit(), point);
    }
    return List.copyOf(selected.values());
  }
  private String text(Object value) { return value == null ? "" : String.valueOf(value); }
}
