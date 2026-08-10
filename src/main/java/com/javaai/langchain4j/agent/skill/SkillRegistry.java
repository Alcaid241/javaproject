/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Agent Skill 的统一注册表。
 *
 * <p>负责按稳定标识发现技能、暴露能力目录并阻止重复注册。调用方应通过注册表获取技能， 不应依赖具体内置技能实现。
 */
@Component
public class SkillRegistry {

  private final Map<String, AgentSkill> skills;

  public SkillRegistry(List<AgentSkill> discoveredSkills) {
    Map<String, AgentSkill> registered = new LinkedHashMap<>();
    for (AgentSkill skill : discoveredSkills) {
      if (skill.id() == null || skill.id().isBlank()) {
        throw new IllegalStateException("Skill ID不能为空: " + skill.getClass().getName());
      }
      AgentSkill previous = registered.putIfAbsent(skill.id(), skill);
      if (previous != null) throw new IllegalStateException("Skill ID重复: " + skill.id());
    }
    this.skills = Map.copyOf(registered);
  }

  public AgentSkill require(String skillId) {
    AgentSkill skill = skills.get(skillId);
    if (skill == null) throw new IllegalArgumentException("Skill未注册: " + skillId);
    return skill;
  }

  public List<SkillDescriptor> descriptors() {
    return skills.values().stream()
        .map(
            skill ->
                new SkillDescriptor(
                    skill.id(),
                    "SKILL_TOOL",
                    skill.version(),
                    skill.category(),
                    skill.taskType(),
                    skill.description()))
        .toList();
  }

  public boolean contains(String skillId) {
    return skills.containsKey(skillId);
  }

  public List<SkillManifest> manifests() {
    return skills.values().stream().map(AgentSkill::manifest).toList();
  }
}
