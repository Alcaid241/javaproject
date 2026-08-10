/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.task;

import com.javaai.langchain4j.contract.VersionedContract;
import java.time.LocalDateTime;
import java.util.Map;

public record AgentTaskEvent(
    String taskId,
    AgentEventType type,
    String stepId,
    String message,
    Map<String, Object> data,
    LocalDateTime timestamp)
    implements VersionedContract {
  public AgentTaskEvent {
    data = data == null ? Map.of() : Map.copyOf(data);
  }

  public static AgentTaskEvent of(
      String id, AgentEventType type, String step, String message, Map<String, Object> data) {
    return new AgentTaskEvent(id, type, step, message, data, LocalDateTime.now());
  }
}
