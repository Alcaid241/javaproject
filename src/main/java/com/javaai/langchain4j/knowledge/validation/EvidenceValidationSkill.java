/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.knowledge.validation;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class EvidenceValidationSkill implements AgentSkill {
  public String id() {
    return "evidence.validate";
  }

  public String description() {
    return "校验证据存在性、来源标记和指标上下文";
  }

  public TaskType taskType() {
    return TaskType.CITATION_VALIDATE;
  }

  public SkillResult execute(AtomicTask task, SkillContext context) {
    List<String> evidence =
        context.observations().values().stream()
            .flatMap(result -> result.evidence().stream())
            .filter(item -> !item.isBlank())
            .distinct()
            .limit(30)
            .toList();
    long cited =
        evidence.stream()
            .filter(item -> item.contains("证据来源") || item.contains("来源文档") || item.contains("文档："))
            .count();
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("evidenceCount", evidence.size());
    data.put("citedEvidenceCount", cited);
    data.put("metricDefinitions", context.metrics().normalizedMetrics());
    data.put("valid", !evidence.isEmpty());
    return evidence.isEmpty()
        ? SkillResult.failure("未检索到可核验的年报证据，禁止生成确定性数据结论", false)
        : SkillResult.success("证据校验通过：" + evidence.size() + " 条", data, evidence);
  }
}
