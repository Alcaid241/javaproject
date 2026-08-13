package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractedFact;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class LlmWikiFactStore {
  private final JdbcTemplate jdbc;

  public LlmWikiFactStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  @Transactional(transactionManager = "transactionManager")
  public void replace(
      UUID documentId, Long userId, List<LlmWikiExtractedFact> facts,
      String skillHash, String requirementsHash) {
    jdbc.update("DELETE FROM llm_wiki_extracted_fact WHERE document_id=?", documentId.toString());
    LocalDateTime now = LocalDateTime.now();
    for (LlmWikiExtractedFact fact : facts) {
      jdbc.update(
          """
          INSERT INTO llm_wiki_extracted_fact(
            document_id,user_id,bank_name,report_year,metric_code,canonical_name,metric_name,metric_scope,raw_value,raw_unit,
            pdf_page,evidence,extraction_status,skill_hash,requirements_hash,created_at)
          VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
          """,
          documentId.toString(), userId, fact.bank(), fact.reportYear(), fact.metricCode(),
          fact.canonicalName(), fact.metricName(),
          fact.scope(), fact.value(), fact.unit(), fact.page(), fact.evidence(), fact.status(),
          skillHash, requirementsHash, now);
    }
  }

  public List<LlmWikiExtractedFact> list(UUID documentId) {
    return jdbc.query(
        """
        SELECT bank_name,report_year,metric_code,canonical_name,metric_name,metric_scope,raw_value,raw_unit,pdf_page,
               evidence,extraction_status
        FROM llm_wiki_extracted_fact WHERE document_id=? ORDER BY pdf_page,id
        """,
        (rs, row) -> new LlmWikiExtractedFact(
            rs.getString("bank_name"), rs.getObject("report_year", Integer.class),
            rs.getString("metric_code"), rs.getString("canonical_name"), rs.getString("metric_name"),
            rs.getString("metric_scope"), rs.getString("raw_value"),
            rs.getString("raw_unit"), rs.getInt("pdf_page"), rs.getString("evidence"),
            rs.getString("extraction_status")),
        documentId.toString());
  }
}
