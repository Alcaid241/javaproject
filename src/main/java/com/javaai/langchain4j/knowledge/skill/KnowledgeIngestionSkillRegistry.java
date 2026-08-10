package com.javaai.langchain4j.knowledge.skill;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Discovers, validates and deterministically orders pluggable document parsing skills. */
@Component
public class KnowledgeIngestionSkillRegistry {

  private final List<KnowledgeIngestionSkill> skills;

  public KnowledgeIngestionSkillRegistry(List<KnowledgeIngestionSkill> discoveredSkills) {
    Map<String, KnowledgeIngestionSkill> byId = new LinkedHashMap<>();
    for (KnowledgeIngestionSkill skill : discoveredSkills) {
      String id = skill.id();
      if (id == null || id.isBlank()) {
        throw new IllegalStateException(
            "Knowledge ingestion skill ID must not be blank: " + skill.getClass().getName());
      }
      KnowledgeIngestionSkill previous = byId.putIfAbsent(id, skill);
      if (previous != null) {
        throw new IllegalStateException("Duplicate knowledge ingestion skill ID: " + id);
      }
    }
    this.skills =
        byId.values().stream()
            .sorted(
                Comparator.comparingInt(KnowledgeIngestionSkill::priority)
                    .reversed()
                    .thenComparing(KnowledgeIngestionSkill::id))
            .toList();
  }

  /** Returns all matching parsers in deterministic preference order. */
  public List<KnowledgeIngestionSkill> supporting(KnowledgeDocumentTask document) {
    return skills.stream().filter(skill -> skill.supports(document)).toList();
  }

  public List<KnowledgeIngestionSkill> skills() {
    return skills;
  }
}
