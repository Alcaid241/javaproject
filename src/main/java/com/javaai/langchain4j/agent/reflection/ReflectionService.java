/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.agent.reflection;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ReflectionService {
  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;
  private final ReflectionEvaluator evaluator;

  public ReflectionService(
      JdbcTemplate jdbc, ObjectMapper objectMapper, ReflectionEvaluator evaluator) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
    this.evaluator = evaluator;
  }

  public ReflectionReport run(int windowDays) {
    int days = Math.max(1, Math.min(windowDays, 90));
    LocalDateTime end = LocalDateTime.now();
    LocalDateTime start = end.minusDays(days);
    ReflectionMetrics metrics = metrics(start);
    List<ReflectionRecommendation> recommendations = evaluator.evaluate(metrics);
    ReflectionReport report =
        new ReflectionReport(
            UUID.randomUUID().toString(), start, end, metrics, recommendations, "CANDIDATE", end);
    jdbc.update(
        """
        INSERT INTO agent_reflection_report
        (id,window_start,window_end,metrics_json,recommendations_json,status,created_at)
        VALUES(?,?,?,?,?,?,?)
        """,
        report.id(),
        start,
        end,
        json(metrics),
        json(recommendations),
        report.status(),
        end);
    return report;
  }

  public ReflectionReport latest() {
    return jdbc.query(
        """
        SELECT id,window_start,window_end,metrics_json,recommendations_json,status,created_at
        FROM agent_reflection_report ORDER BY created_at DESC LIMIT 1
        """,
        rs -> {
          if (!rs.next()) return null;
          return new ReflectionReport(
              rs.getString("id"),
              rs.getTimestamp("window_start").toLocalDateTime(),
              rs.getTimestamp("window_end").toLocalDateTime(),
              read(rs.getString("metrics_json"), ReflectionMetrics.class),
              readList(rs.getString("recommendations_json")),
              rs.getString("status"),
              rs.getTimestamp("created_at").toLocalDateTime());
        });
  }

  private ReflectionMetrics metrics(LocalDateTime start) {
    long executions = count("SELECT COUNT(*) FROM agent_execution WHERE created_at>=?", start);
    long failed =
        count(
            "SELECT COUNT(*) FROM agent_execution WHERE created_at>=? AND status='FAILED'", start);
    long skillCalls = count("SELECT COUNT(*) FROM skill_execution WHERE created_at>=?", start);
    long retries =
        count("SELECT COUNT(*) FROM skill_execution WHERE created_at>=? AND attempt>1", start);
    long retrievals = count("SELECT COUNT(*) FROM retrieval_log WHERE created_at>=?", start);
    long hits = count("SELECT COUNT(*) FROM retrieval_log WHERE created_at>=? AND hit=1", start);
    long rejected =
        count(
            "SELECT COALESCE(SUM(rejected_claims),0) FROM answer_evaluation WHERE created_at>=?",
            start);
    Number duration =
        jdbc.queryForObject(
            "SELECT COALESCE(AVG(duration_ms),0) FROM skill_execution WHERE created_at>=?",
            Number.class,
            Timestamp.valueOf(start));
    return new ReflectionMetrics(
        executions,
        rate(failed, executions),
        rate(hits, retrievals),
        rate(retries, skillCalls),
        rejected,
        duration == null ? 0 : duration.doubleValue());
  }

  private long count(String sql, LocalDateTime start) {
    Number result = jdbc.queryForObject(sql, Number.class, Timestamp.valueOf(start));
    return result == null ? 0 : result.longValue();
  }

  private double rate(long value, long total) {
    return total == 0 ? 0 : (double) value / total;
  }

  private String json(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception error) {
      throw new IllegalStateException("无法序列化 Reflection 报告", error);
    }
  }

  private <T> T read(String value, Class<T> type) {
    try {
      return objectMapper.readValue(value, type);
    } catch (Exception error) {
      throw new IllegalStateException("无法读取 Reflection 报告", error);
    }
  }

  private List<ReflectionRecommendation> readList(String value) {
    try {
      return objectMapper.readValue(
          value,
          objectMapper
              .getTypeFactory()
              .constructCollectionType(List.class, ReflectionRecommendation.class));
    } catch (Exception error) {
      throw new IllegalStateException("无法读取 Reflection 建议", error);
    }
  }
}
