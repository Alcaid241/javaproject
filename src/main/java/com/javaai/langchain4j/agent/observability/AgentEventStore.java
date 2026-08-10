/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.agent.observability;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.task.AgentEventType;
import com.javaai.langchain4j.agent.task.AgentTaskEvent;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AgentEventStore {
  private static final Logger log = LoggerFactory.getLogger(AgentEventStore.class);
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public AgentEventStore(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  public void append(AgentTaskEvent event) {
    try {
      jdbc.update(
          """
          INSERT INTO agent_event(execution_id,event_type,step_id,message,data_json,created_at)
          VALUES(?,?,?,?,?,?)
          """,
          event.taskId(),
          event.type().name(),
          event.stepId(),
          event.message(),
          json.writeValueAsString(event.data()),
          event.timestamp());
    } catch (Exception error) {
      log.warn("Agent event persistence degraded: {}", error.getMessage());
    }
  }

  public List<AgentTaskEvent> find(String executionId) {
    return jdbc.query(
        """
        SELECT execution_id,event_type,step_id,message,data_json,created_at FROM agent_event
        WHERE execution_id=? ORDER BY id ASC
        """,
        (rs, row) ->
            new AgentTaskEvent(
                rs.getString("execution_id"),
                AgentEventType.valueOf(rs.getString("event_type")),
                rs.getString("step_id"),
                rs.getString("message"),
                data(rs.getString("data_json")),
                rs.getTimestamp("created_at").toLocalDateTime()),
        executionId);
  }

  private Map<String, Object> data(String value) {
    try {
      return json.readValue(value, new TypeReference<>() {});
    } catch (Exception e) {
      return Map.of();
    }
  }
}
