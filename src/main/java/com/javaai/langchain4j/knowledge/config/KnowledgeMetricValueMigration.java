package com.javaai.langchain4j.knowledge.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Component;

/** Idempotently upgrades legacy monetary MetricValue nodes to the graph storage unit 百万元. */
@Component
public class KnowledgeMetricValueMigration {
  private static final Logger log = LoggerFactory.getLogger(KnowledgeMetricValueMigration.class);
  private final Neo4jClient neo4j;

  public KnowledgeMetricValueMigration(Neo4jClient neo4j) {
    this.neo4j = neo4j;
  }

  @Order(-90)
  @EventListener(ApplicationReadyEvent.class)
  public void migrate() {
    try {
      neo4j
          .query(
              """
              // 文档抽取节点保留了原始值和原始单位；始终以它们重算，可修复曾被错误放大的旧数据。
              MATCH (value:MetricValue)
              WHERE coalesce(value.completionOrigin, 'DOCUMENT_EXTRACTION') = 'DOCUMENT_EXTRACTION'
                AND value.rawValue IS NOT NULL
                AND value.rawUnit IN ['元', '千元', '万元', '百万元', '亿元']
              WITH value,
                   toFloat(replace(replace(toString(value.rawValue), ',', ''), value.rawUnit, ''))
                     AS rawNumber,
                   CASE value.rawUnit
                     WHEN '元' THEN 1.0
                     WHEN '千元' THEN 1000.0
                     WHEN '万元' THEN 10000.0
                     WHEN '百万元' THEN 1000000.0
                     WHEN '亿元' THEN 100000000.0
                   END AS multiplier
              WHERE rawNumber IS NOT NULL
              SET value.numericValue = rawNumber * multiplier / 1000000.0,
                  value.unit = '百万元',
                  value.updatedAt = datetime()
              WITH count(value) AS documentMigrated
              MATCH (value:MetricValue)
              WHERE value.numericValue IS NOT NULL
                AND coalesce(value.completionOrigin, '') <> 'DOCUMENT_EXTRACTION'
                AND value.unit IN ['元', '千元', '万元', '亿元']
              WITH documentMigrated, value,
                   CASE value.unit
                     WHEN '元' THEN 1.0
                     WHEN '千元' THEN 1000.0
                     WHEN '万元' THEN 10000.0
                     WHEN '亿元' THEN 100000000.0
                   END AS multiplier
              SET value.numericValue = value.numericValue * multiplier / 1000000.0,
                  value.unit = '百万元',
                  value.updatedAt = datetime()
              RETURN documentMigrated + count(value) AS migrated
              """)
          .fetchAs(Long.class)
          .mappedBy((typeSystem, record) -> record.get("migrated").asLong(0))
          .one()
          .ifPresent(count -> log.info("MetricValue金额单位迁移完成: migrated={}", count));
    } catch (RuntimeException error) {
      log.warn("MetricValue金额单位迁移暂未执行: {}", error.getMessage());
    }
  }
}
