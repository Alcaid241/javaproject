/** 文件职责：集中声明对应模块的 Spring Bean 和运行参数。 */
package com.javaai.langchain4j.knowledge.config;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class KnowledgeSchemaMigration {
  private final JdbcTemplate jdbc;

  public KnowledgeSchemaMigration(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Order(-100)
  @EventListener(ApplicationReadyEvent.class)
  public void migrate() {
    addColumn("knowledge_document", "processed_chunks", "INT NOT NULL DEFAULT 0");
    addColumn("knowledge_document", "current_chunk", "INT NULL");
    addColumn("knowledge_document", "pipeline_version", "VARCHAR(32) NOT NULL DEFAULT 'legacy'");
    addColumn("knowledge_document", "graph_space", "VARCHAR(32) NOT NULL DEFAULT 'legacy'");
    addColumn("llm_wiki_extracted_fact", "metric_code", "VARCHAR(100) NULL");
    addColumn("llm_wiki_extracted_fact", "canonical_name", "VARCHAR(255) NULL");
    addColumn("knowledge_document_chunk", "attempts", "INT NOT NULL DEFAULT 0");
    addColumn("knowledge_document_chunk", "duration_ms", "BIGINT NULL");
    addColumn("knowledge_document_chunk", "error_message", "VARCHAR(1000) NULL");
    addColumn("agent_execution", "final_answer", "LONGTEXT NULL");
    addColumn("chat_conversation", "pinned", "BOOLEAN NOT NULL DEFAULT FALSE");
    addColumn("annual_report_metric_candidate", "raw_unit", "VARCHAR(32) NULL");
    addColumn(
        "annual_report_metric_candidate", "value_type", "VARCHAR(32) NOT NULL DEFAULT 'NUMBER'");
    addColumn(
        "annual_report_metric_candidate",
        "metric_qualifier",
        "VARCHAR(64) NOT NULL DEFAULT 'STANDARD'");
    addColumn(
        "annual_report_metric_candidate",
        "binding_status",
        "VARCHAR(32) NOT NULL DEFAULT 'LEGACY'");
    addColumn(
        "annual_report_metric_candidate",
        "period_type",
        "VARCHAR(32) NOT NULL DEFAULT 'ANNUAL'");
  }

  private void addColumn(String table, String column, String definition) {
    Integer count =
        jdbc.queryForObject(
            """
            SELECT COUNT(*) FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
            """,
            Integer.class,
            table,
            column);
    if (count != null && count == 0)
      jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
  }
}
