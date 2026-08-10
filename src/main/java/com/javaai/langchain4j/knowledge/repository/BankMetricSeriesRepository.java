/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.knowledge.repository;

import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import java.util.*;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Repository;

@Repository
public class BankMetricSeriesRepository {
  private final Neo4jClient neo4j;

  public BankMetricSeriesRepository(Neo4jClient neo4j) {
    this.neo4j = neo4j;
  }

  public List<BankMetricPoint> find(
      Long userId, List<String> banks, List<Integer> years, List<String> metricCodes) {
    Collection<Map<String, Object>> rows =
        neo4j
            .query(
                """
MATCH (bank:Bank)-[:PUBLISHED]->(document:KnowledgeDocument)
MATCH (document)-[:FOR_PERIOD]->(period:ReportingPeriod)
MATCH (document)-[:REPORTS]->(value:MetricValue)-[:OF_METRIC]->(metric:Metric)
	WHERE value.numericValue IS NOT NULL
	  AND coalesce(value.superseded, false) = false
		  AND (size($banks) = 0 OR
		       replace(replace(bank.name, '股份有限公司', ''), '有限公司', '') IN $banks)
  AND (size($years) = 0 OR period.year IN $years)
  AND (size($metricCodes) = 0 OR metric.code IN $metricCodes)
	RETURN bank.name AS bank, period.year AS year, metric.code AS metricCode,
	       metric.name AS metricName, value.numericValue AS numericValue,
	       coalesce(value.unit, metric.unit, '') AS unit,
	       coalesce(value.evidence, value.rawValue, '') AS evidence,
	       coalesce(document.fileName, '') AS documentName,
	       coalesce(value.validationStatus, 'VALID') AS validationStatus,
	       value.updatedAt AS updatedAt
	ORDER BY bank.name, metric.code, period.year,
	         CASE coalesce(value.validationStatus, 'VALID')
	           WHEN 'CONFIRMED_BY_USER' THEN 3
	           WHEN 'VALID' THEN 2
	           WHEN 'AUTO_CONFIRMED' THEN 1
	           ELSE 0
	         END DESC,
	         value.updatedAt DESC
""")
            .bind(banks == null ? List.of() : banks)
            .to("banks")
            .bind(years == null ? List.of() : years)
            .to("years")
            .bind(metricCodes == null ? List.of() : metricCodes)
            .to("metricCodes")
            .fetch()
            .all();
    Map<String, BankMetricPoint> selected = new LinkedHashMap<>();
    for (Map<String, Object> row : rows) {
      BankMetricPoint point = point(row);
      String normalizedBank =
          point.bank().replace("股份有限公司", "").replace("有限公司", "");
      String key = normalizedBank + "|" + point.year() + "|" + point.metricCode();
      selected.putIfAbsent(key, point);
    }
    return List.copyOf(selected.values());
  }

  private BankMetricPoint point(Map<String, Object> row) {
    return new BankMetricPoint(
        String.valueOf(row.get("bank")),
        ((Number) row.get("year")).intValue(),
        String.valueOf(row.get("metricCode")),
        String.valueOf(row.get("metricName")),
	        ((Number) row.get("numericValue")).doubleValue(),
        text(row.get("unit")),
        text(row.get("evidence")),
        text(row.get("documentName")));
  }

  private String text(Object value) {
    return value == null ? "" : String.valueOf(value);
  }
}
