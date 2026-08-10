/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.knowledge.annualreport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Audit/review store. VALID rows may flow downstream; CONFLICT and REJECTED rows remain
 * quarantined.
 */
@Repository
public class AnnualReportMetricCandidateStore {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public AnnualReportMetricCandidateStore(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  @Transactional(transactionManager = "transactionManager")
  public void replace(UUID documentId, Long userId, List<ValidatedMetricCandidate> candidates) {
    jdbc.update(
        "DELETE FROM annual_report_metric_candidate WHERE document_id=?", documentId.toString());
    LocalDateTime now = LocalDateTime.now();
    for (ValidatedMetricCandidate item : candidates) {
      jdbc.update(
          """
          INSERT INTO annual_report_metric_candidate(
            document_id,user_id,metric_code,metric_name,raw_value,normalized_value,
            raw_unit,normalized_unit,report_year,metric_scope,value_type,metric_qualifier,
            binding_status,period_type,pdf_page,evidence,evidence_source,
            validation_status,issues_json,created_at,updated_at)
          VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
          """,
          documentId.toString(),
          userId,
          item.metricCode(),
          item.metricName(),
          item.rawValue(),
          item.normalizedValue(),
          item.rawUnit(),
          item.normalizedUnit(),
          item.reportYear(),
          item.scope(),
          item.valueType(),
          item.qualifier(),
          item.bindingStatus(),
          item.periodType(),
          item.page(),
          item.evidence(),
          item.evidenceSource(),
          item.status().name(),
          issues(item),
          Timestamp.valueOf(now),
          Timestamp.valueOf(now));
    }
  }

  /** 返回可直接进入图谱的候选；冲突和拒绝记录继续留在审计表中。 */
  public List<ValidatedMetricCandidate> valid(UUID documentId) {
    return list(documentId, "validation_status='VALID'");
  }

  /** 返回允许进入向量库的有效及不确定证据；硬拒绝记录仅保留在审计表。 */
  public List<ValidatedMetricCandidate> vectorEligible(UUID documentId) {
    return list(documentId, "validation_status <> 'REJECTED'");
  }

  private List<ValidatedMetricCandidate> list(UUID documentId, String statusClause) {
    return jdbc.query(
        ("""
        SELECT metric_code,metric_name,raw_value,raw_unit,normalized_value,normalized_unit,
               report_year,metric_scope,value_type,metric_qualifier,binding_status,period_type,
               pdf_page,evidence,evidence_source,validation_status,issues_json
        FROM annual_report_metric_candidate
        WHERE document_id=? AND %s
        ORDER BY pdf_page,id
        """).formatted(statusClause),
        (rs, row) ->
            new ValidatedMetricCandidate(
                rs.getString("metric_code"),
                rs.getString("metric_name"),
                rs.getString("raw_value"),
                rs.getString("raw_unit"),
                rs.getBigDecimal("normalized_value"),
                rs.getString("normalized_unit"),
                rs.getInt("report_year"),
                rs.getString("metric_scope"),
                rs.getString("value_type"),
                rs.getString("metric_qualifier"),
                rs.getString("binding_status"),
                rs.getString("period_type"),
                rs.getInt("pdf_page"),
                rs.getString("evidence"),
                rs.getString("evidence_source"),
                ValidatedMetricCandidate.Status.valueOf(rs.getString("validation_status")),
                parseIssues(rs.getString("issues_json"))),
        documentId.toString());
  }

  private List<String> parseIssues(String value) {
    if (value == null || value.isBlank()) return List.of();
    try {
      return json.readValue(value, new TypeReference<>() {});
    } catch (JsonProcessingException error) {
      return List.of(value);
    }
  }

  private String issues(ValidatedMetricCandidate item) {
    try {
      return json.writeValueAsString(item.issues());
    } catch (JsonProcessingException error) {
      throw new IllegalStateException("Cannot serialize metric validation issues", error);
    }
  }
}
