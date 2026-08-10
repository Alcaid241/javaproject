package com.javaai.langchain4j.prompt;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PromptGovernanceServiceTest {
    @Test void everyRegisteredPromptHasAnExplicitLifecycle() {
        PromptRegistry registry=new ClasspathPromptRegistry();
        PromptGovernanceService governance=new PromptGovernanceService(registry);
        assertDoesNotThrow(governance::validate);
        assertEquals(registry.descriptors().size(),governance.catalog().size());
        assertTrue(governance.catalog().stream().anyMatch(p->p.descriptor().id().equals("system.general-chat")
                && p.lifecycle().equals("ACTIVE")));
        assertTrue(governance.catalog().stream().anyMatch(p->p.descriptor().id().equals("execution.action-selector")
                && p.lifecycle().equals("RESERVED")));
    }

    @Test void runtimeResolutionIsVisible() {
        PromptRegistry registry=new ClasspathPromptRegistry();
        registry.get("memory.conversation-summary");
        assertEquals(1,registry.usage().stream().filter(p->p.descriptor().id().equals("memory.conversation-summary"))
                .findFirst().orElseThrow().resolutionCount());
    }
}
