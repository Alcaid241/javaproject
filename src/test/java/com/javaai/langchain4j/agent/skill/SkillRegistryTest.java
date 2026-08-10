package com.javaai.langchain4j.agent.skill;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SkillRegistryTest {

    @Test
    void registersAndResolvesSkill() {
        AgentSkill skill = skill("test.skill");
        SkillRegistry registry = new SkillRegistry(List.of(skill));

        assertEquals(skill, registry.require("test.skill"));
        assertEquals(1, registry.descriptors().size());
    }

    @Test
    void rejectsDuplicateSkillId() {
        assertThrows(IllegalStateException.class,
                () -> new SkillRegistry(List.of(skill("same"), skill("same"))));
    }

    private AgentSkill skill(String id) {
        return new AgentSkill() {
            public String id() { return id; }
            public String description() { return "test"; }
            public TaskType taskType() { return TaskType.DOCUMENT_LOCATE; }
            public SkillResult execute(AtomicTask task, SkillContext context) {
                return SkillResult.success("ok", null, null);
            }
        };
    }
}
