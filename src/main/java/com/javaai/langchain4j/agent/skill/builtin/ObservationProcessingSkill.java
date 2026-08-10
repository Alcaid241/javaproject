/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill.builtin;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ObservationProcessingSkill implements AgentSkill {
  private final String id;
  private final TaskType taskType;
  private final String description;

  public ObservationProcessingSkill(String id, TaskType taskType, String description) {
    this.id = id;
    this.taskType = taskType;
    this.description = description;
  }

  public String id() {
    return id;
  }

  public String description() {
    return description;
  }

  public TaskType taskType() {
    return taskType;
  }

  public SkillResult execute(AtomicTask task, SkillContext context) {
    List<String> evidence =
        context.observations().values().stream()
            .flatMap(result -> result.evidence().stream())
            .distinct()
            .limit(20)
            .toList();
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("taskInput", task.input());
    data.put("metricDefinitions", context.metrics().normalizedMetrics());
    data.put(
        "upstreamSummaries",
        context.observations().entrySet().stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    Map.Entry::getKey,
                    entry -> entry.getValue().summary(),
                    (left, right) -> left,
                    LinkedHashMap::new)));
    data.put("evidenceSufficient", !evidence.isEmpty());
    return SkillResult.success(description, data, evidence);
  }
}
