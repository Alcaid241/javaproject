/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.agent.perception.OutputFormat;
import com.javaai.langchain4j.agent.perception.PerceptionResult;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class UserProfileInferenceService {
  private final JdbcTemplate jdbc;
  private final UserPreferenceService preferences;
  private final ExecutorService executor;
  private final int minEvidence;
  private final double minConfidence;

  public UserProfileInferenceService(
      JdbcTemplate jdbc,
      UserPreferenceService preferences,
      @Qualifier("contextCompressionExecutor") ExecutorService executor,
      @Value("${memory.profile.min-evidence:3}") int minEvidence,
      @Value("${memory.profile.min-confidence:0.7}") double minConfidence) {
    this.jdbc = jdbc;
    this.preferences = preferences;
    this.executor = executor;
    this.minEvidence = Math.max(2, minEvidence);
    this.minConfidence = Math.max(0.5, Math.min(minConfidence, 0.95));
  }

  public void observeAsync(Long userId, PerceptionResult perception) {
    try {
      executor.execute(() -> observe(userId, perception));
    } catch (java.util.concurrent.RejectedExecutionException ignored) {
    }
  }

  void observe(Long userId, PerceptionResult perception) {
    if (userId == null || perception == null || perception.confidence() < 0.6) return;
    perception.banks().forEach(value -> upsert(userId, "BANK", value, perception.confidence()));
    perception.metrics().forEach(value -> upsert(userId, "METRIC", value, perception.confidence()));
    if (perception.outputFormat() != null && perception.outputFormat() != OutputFormat.DEFAULT) {
      upsert(userId, "OUTPUT_FORMAT", perception.outputFormat().name(), perception.confidence());
    }
  }

  public List<UserProfileCandidate> list(Long userId) {
    return jdbc.query(
        """
        SELECT * FROM user_profile_candidate WHERE user_id=? ORDER BY updated_at DESC
        """,
        (rs, row) -> map(rs),
        userId);
  }

  public UserProfileCandidate confirm(long id, Long userId) {
    UserProfileCandidate candidate = require(id, userId);
    if (candidate.evidenceCount() < minEvidence || candidate.confidence() < minConfidence) {
      throw new IllegalStateException("画像候选证据不足，暂不能确认");
    }
    if (!"CONFIRMED".equals(candidate.status())) {
      preferences.applyInferred(userId, candidate.category(), candidate.value());
      jdbc.update(
          "UPDATE user_profile_candidate SET status='CONFIRMED',confirmed_at=?,updated_at=? WHERE"
              + " id=? AND user_id=?",
          LocalDateTime.now(),
          LocalDateTime.now(),
          id,
          userId);
    }
    return require(id, userId);
  }

  public UserProfileCandidate reject(long id, Long userId) {
    require(id, userId);
    jdbc.update(
        "UPDATE user_profile_candidate SET status='REJECTED',updated_at=? WHERE id=? AND user_id=?",
        LocalDateTime.now(),
        id,
        userId);
    return require(id, userId);
  }

  private void upsert(Long userId, String category, String value, double confidence) {
    if (value == null || value.isBlank()) return;
    LocalDateTime now = LocalDateTime.now();
    jdbc.update(
        """
INSERT INTO user_profile_candidate
  (user_id,category,candidate_value,evidence_count,confidence,status,first_seen_at,updated_at)
VALUES(?,?,?,1,?,'CANDIDATE',?,?)
ON DUPLICATE KEY UPDATE
  evidence_count=evidence_count+1,
  confidence=GREATEST(confidence,VALUES(confidence)),
  status=IF(status='REJECTED','REJECTED',status),updated_at=VALUES(updated_at)
""",
        userId,
        category,
        value.trim(),
        Math.max(0, Math.min(confidence, 1)),
        now,
        now);
  }

  private UserProfileCandidate require(long id, Long userId) {
    return jdbc
        .query(
            "SELECT * FROM user_profile_candidate WHERE id=? AND user_id=?",
            (rs, row) -> map(rs),
            id,
            userId)
        .stream()
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("画像候选不存在"));
  }

  private UserProfileCandidate map(java.sql.ResultSet rs) throws java.sql.SQLException {
    Timestamp confirmed = rs.getTimestamp("confirmed_at");
    return new UserProfileCandidate(
        rs.getLong("id"),
        rs.getLong("user_id"),
        rs.getString("category"),
        rs.getString("candidate_value"),
        rs.getInt("evidence_count"),
        rs.getDouble("confidence"),
        rs.getString("status"),
        rs.getTimestamp("first_seen_at").toLocalDateTime(),
        rs.getTimestamp("updated_at").toLocalDateTime(),
        confirmed == null ? null : confirmed.toLocalDateTime());
  }
}
