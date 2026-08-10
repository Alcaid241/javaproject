package com.javaai.langchain4j.prompt;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClasspathPromptRegistryTest {

    private final PromptRegistry registry = new ClasspathPromptRegistry();

    @Test
    void loadsAndComposesBankSystemModules() {
        String prompt = registry.compose(List.of(
                "system.bank-agent-role",
                "system.domain-boundary",
                "system.evidence-policy",
                "system.safety-policy",
                "system.response-policy"
        ));

        assertTrue(prompt.contains("银行年报垂直领域智能分析助手"));
        assertTrue(prompt.contains("不得编造年报数据"));
        assertTrue(prompt.contains("不展示隐藏思维过程"));
    }

    @Test
    void rejectsUnknownPromptOrVersion() {
        assertThrows(IllegalArgumentException.class, () -> registry.get("missing.prompt"));
        assertThrows(
                IllegalArgumentException.class,
                () -> registry.get("system.bank-agent-role", "9.9.9")
        );
    }

    @Test
    void loadsCurrentMessageSemanticRoutePrompt() {
        String prompt = registry.get("perception.route-classifier");

        assertTrue(prompt.contains("GENERAL_CHAT"));
        assertTrue(prompt.contains("UNCERTAIN"));
        assertTrue(prompt.contains("最新一条消息"));
    }
}
