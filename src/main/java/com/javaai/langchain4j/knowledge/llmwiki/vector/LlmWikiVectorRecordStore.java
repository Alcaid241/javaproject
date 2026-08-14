package com.javaai.langchain4j.knowledge.llmwiki.vector;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Persists Pinecone IDs so document replacement and deletion can remove obsolete vectors. */
@Repository
public class LlmWikiVectorRecordStore {
  private final JdbcTemplate jdbc;

  public LlmWikiVectorRecordStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  public List<String> listIds(String documentId) {
    return jdbc.queryForList(
        "SELECT vector_id FROM llm_wiki_vector_record WHERE document_id=? ORDER BY vector_id",
        String.class, documentId);
  }

  @Transactional(transactionManager = "transactionManager")
  public void replace(String documentId, List<String> ids) {
    jdbc.update("DELETE FROM llm_wiki_vector_record WHERE document_id=?", documentId);
    LocalDateTime now = LocalDateTime.now();
    for (String id : ids) {
      jdbc.update(
          "INSERT INTO llm_wiki_vector_record(document_id,vector_id,created_at) VALUES(?,?,?)",
          documentId, id, now);
    }
  }

  public void delete(String documentId) {
    jdbc.update("DELETE FROM llm_wiki_vector_record WHERE document_id=?", documentId);
  }
}
