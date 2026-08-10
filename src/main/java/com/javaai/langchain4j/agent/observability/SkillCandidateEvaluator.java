/** 文件职责：执行对应流程的规则校验、保护或决策判断。 */
package com.javaai.langchain4j.agent.observability;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SkillCandidateEvaluator {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public SkillCandidateEvaluator(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  public SkillCandidate evaluateAndPersist(String executionId) {
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            """
            SELECT skill_id,status,duration_ms,input_tokens,output_tokens FROM skill_execution
            WHERE execution_id=? ORDER BY id
            """,
            executionId);
    List<String> workflow =
        rows.stream()
            .filter(r -> "COMPLETED".equals(r.get("status")))
            .map(r -> String.valueOf(r.get("skill_id")))
            .distinct()
            .toList();
    long failures = rows.stream().filter(r -> !"COMPLETED".equals(r.get("status"))).count();
    int tokens =
        rows.stream()
            .mapToInt(r -> number(r.get("input_tokens")) + number(r.get("output_tokens")))
            .sum();
    double score =
        Math.min(
            1,
            workflow.size() * 0.18
                + (workflow.size() >= 3 ? 0.25 : 0)
                + (failures == 0 ? 0.2 : 0)
                + (tokens > 500 ? 0.1 : 0));
    List<String> reasons = new ArrayList<>();
    if (workflow.size() >= 3) reasons.add("Contains at least three reusable capability steps");
    if (failures == 0 && !rows.isEmpty())
      reasons.add("All observed skill executions completed successfully");
    if (tokens > 500)
      reasons.add("Workflow encapsulation can reduce repeated planning and token usage");
    boolean recommended = score >= 0.65;
    SkillCandidate candidate =
        new SkillCandidate(
            executionId, recommended, score, workflow, List.copyOf(reasons), "CANDIDATE");
    try {
      jdbc.update(
          """
INSERT INTO skill_candidate(execution_id,recommended,score,workflow_json,reasons_json,status,created_at)
VALUES(?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE recommended=VALUES(recommended),score=VALUES(score),
workflow_json=VALUES(workflow_json),reasons_json=VALUES(reasons_json)
""",
          executionId,
          recommended,
          score,
          json.writeValueAsString(workflow),
          json.writeValueAsString(reasons),
          "CANDIDATE",
          LocalDateTime.now());
    } catch (Exception error) {
      throw new IllegalStateException("Cannot persist skill candidate", error);
    }
    return candidate;
  }

  public SkillCandidate find(String executionId) {
    try {
      return jdbc.queryForObject(
          """
SELECT recommended,score,workflow_json,reasons_json,status FROM skill_candidate WHERE execution_id=?
""",
          (rs, row) ->
              new SkillCandidate(
                  executionId,
                  rs.getBoolean("recommended"),
                  rs.getDouble("score"),
                  strings(rs.getString("workflow_json")),
                  strings(rs.getString("reasons_json")),
                  rs.getString("status")),
          executionId);
    } catch (org.springframework.dao.EmptyResultDataAccessException ignored) {
      return null;
    }
  }

  private List<String> strings(String value) {
    try {
      return json.readValue(
          value, json.getTypeFactory().constructCollectionType(List.class, String.class));
    } catch (Exception e) {
      return List.of();
    }
  }

  private int number(Object value) {
    return value instanceof Number n ? n.intValue() : 0;
  }
}
