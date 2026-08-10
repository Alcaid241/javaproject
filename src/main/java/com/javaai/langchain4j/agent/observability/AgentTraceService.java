/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.agent.observability;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AgentTraceService {
  private final AgentEventStore events;
  private final SkillCandidateEvaluator candidates;
  private final JdbcTemplate jdbc;

  public AgentTraceService(
      AgentEventStore events, SkillCandidateEvaluator candidates, JdbcTemplate jdbc) {
    this.events = events;
    this.candidates = candidates;
    this.jdbc = jdbc;
  }

  public AgentTrace trace(String id) {
    Map<String, Object> metrics = new LinkedHashMap<>();
    Map<String, Object> skill =
        jdbc.queryForMap(
            """
SELECT COALESCE(SUM(duration_ms),0) skillDurationMs,COALESCE(SUM(input_tokens),0) inputTokens,
COALESCE(SUM(output_tokens),0) outputTokens,COUNT(*) attempts FROM skill_execution WHERE execution_id=?
""",
            id);
    metrics.putAll(skill);
    metrics.put(
        "retrievalDurationMs",
        jdbc.queryForObject(
            "SELECT COALESCE(SUM(duration_ms),0) FROM retrieval_log WHERE execution_id=?",
            Long.class,
            id));
    return new AgentTrace(id, events.find(id), Map.copyOf(metrics), candidates.find(id));
  }
}
