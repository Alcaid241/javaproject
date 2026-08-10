/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill;

import com.javaai.langchain4j.agent.planning.PlanningCapabilityCatalog;
import org.springframework.stereotype.Component;

@Component
public class SkillCatalogValidator {
  public SkillCatalogValidator(
      SkillRegistry registry, PlanningCapabilityCatalog capabilityCatalog) {
    capabilityCatalog
        .capabilities()
        .forEach(
            (taskType, skillId) -> {
              AgentSkill skill = registry.require(skillId);
              if (skill.taskType() != taskType) {
                throw new IllegalStateException("规划能力与Skill类型不匹配: " + taskType + " -> " + skillId);
              }
            });
  }
}
