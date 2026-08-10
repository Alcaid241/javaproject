package com.javaai.langchain4j.agent.reflection;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReflectionEvaluatorTest {
    private final ReflectionEvaluator evaluator = new ReflectionEvaluator();

    @Test
    void createsControlledCandidatesForDegradedMetrics() {
        var recommendations = evaluator.evaluate(
                new ReflectionMetrics(30, 0.25, 0.40, 0.30, 3, 20_000));

        assertThat(recommendations).extracting(ReflectionRecommendation::code)
                .contains("LOW_RETRIEVAL_HIT", "HIGH_EXECUTION_FAILURE", "HIGH_SKILL_RETRY",
                        "UNSUPPORTED_CLAIMS", "SLOW_SKILLS")
                .doesNotContain("INSUFFICIENT_SAMPLE");
        assertThat(recommendations).allMatch(item -> item.proposedAction() != null
                && !item.proposedAction().isBlank());
    }

    @Test
    void refusesPromptChangesWhenSampleIsTooSmall() {
        var recommendations = evaluator.evaluate(
                new ReflectionMetrics(2, 0, 1, 0, 0, 100));
        assertThat(recommendations).extracting(ReflectionRecommendation::code)
                .containsExactly("INSUFFICIENT_SAMPLE");
    }
}
