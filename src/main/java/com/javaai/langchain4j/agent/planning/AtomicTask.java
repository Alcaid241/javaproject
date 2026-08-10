/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.planning;

import com.javaai.langchain4j.contract.VersionedContract;
import java.util.List;
import java.util.Map;

public record AtomicTask(
    String id,
    TaskType type,
    String description,
    Map<String, Object> input,
    List<String> dependencies,
    String skillId,
    int maxRetries,
    boolean required,
    String acceptanceCriteria,
    TaskStatus status)
    implements VersionedContract {
  public AtomicTask {
    if (id == null || id.isBlank())
      throw new IllegalArgumentException("Atomic task id is required");
    if (type == null) throw new IllegalArgumentException("Atomic task type is required");
    if (description == null || description.isBlank())
      throw new IllegalArgumentException("Atomic task description is required");
    if (skillId == null || skillId.isBlank())
      throw new IllegalArgumentException("Atomic task skillId is required");
    if (maxRetries < 0 || maxRetries > 3)
      throw new IllegalArgumentException("Atomic task maxRetries must be between 0 and 3");
    if (acceptanceCriteria == null || acceptanceCriteria.isBlank())
      throw new IllegalArgumentException("Atomic task acceptance criteria is required");
    input = input == null ? Map.of() : Map.copyOf(input);
    dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
    if (dependencies.contains(id))
      throw new IllegalArgumentException("Atomic task cannot depend on itself");
    if (dependencies.stream().distinct().count() != dependencies.size())
      throw new IllegalArgumentException("Atomic task dependencies must be unique");
    status = status == null ? TaskStatus.PENDING : status;
  }
}
