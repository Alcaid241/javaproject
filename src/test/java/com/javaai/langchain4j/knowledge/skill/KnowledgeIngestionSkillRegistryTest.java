package com.javaai.langchain4j.knowledge.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class KnowledgeIngestionSkillRegistryTest {

  @Test
  void ordersSupportingPluginsByPriorityThenStableId() {
    KnowledgeIngestionSkill low = skill("z-low", 10, true);
    KnowledgeIngestionSkill first = skill("a-first", 20, true);
    KnowledgeIngestionSkill second = skill("b-second", 20, true);
    KnowledgeIngestionSkill unsupported = skill("top-unsupported", 100, false);

    var registry =
        new KnowledgeIngestionSkillRegistry(List.of(low, second, unsupported, first));

    assertEquals(
        List.of("a-first", "b-second", "z-low"),
        registry.supporting(null).stream().map(KnowledgeIngestionSkill::id).toList());
  }

  @Test
  void rejectsDuplicatePluginIds() {
    var error =
        assertThrows(
            IllegalStateException.class,
            () ->
                new KnowledgeIngestionSkillRegistry(
                    List.of(skill("duplicate", 1, true), skill("duplicate", 2, true))));

    assertEquals("Duplicate knowledge ingestion skill ID: duplicate", error.getMessage());
  }

  private KnowledgeIngestionSkill skill(String id, int priority, boolean supports) {
    return new KnowledgeIngestionSkill() {
      @Override
      public String id() {
        return id;
      }

      @Override
      public int priority() {
        return priority;
      }

      @Override
      public boolean supports(KnowledgeDocumentTask document) {
        return supports;
      }

      @Override
      public Optional<PreparedIngestionDocument> execute(KnowledgeDocumentTask document) {
        return Optional.empty();
      }
    };
  }
}
