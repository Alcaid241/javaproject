/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.planning;

import com.javaai.langchain4j.contract.VersionedContract;
import java.time.LocalDateTime;
import java.util.List;

public record ExecutionPlan(
    String planId,
    String userGoal,
    List<AtomicTask> steps,
    String generatedBy,
    LocalDateTime createdAt)
    implements VersionedContract {
  public ExecutionPlan {
    steps = steps == null ? List.of() : List.copyOf(steps);
    createdAt = createdAt == null ? LocalDateTime.now() : createdAt;
  }
}
