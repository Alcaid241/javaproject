package com.javaai.langchain4j.agent.resilience;

import com.javaai.langchain4j.agent.skill.SkillResult;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import static org.assertj.core.api.Assertions.assertThat;

class FailureClassifierTest {
    private final FailureClassifier classifier = new FailureClassifier();

    @Test void classifiesTimeoutAndEmptyRetrieval() {
        assertThat(classifier.classify(new TimeoutException(), null)).isEqualTo(FailureType.LLM_TIMEOUT);
        assertThat(classifier.classify(null,
                SkillResult.success("empty", Map.of("count", 0), java.util.List.of())))
                .isEqualTo(FailureType.EMPTY_RETRIEVAL);
    }

    @Test void neverRetriesPermissionOrMissingParameters() {
        SkillRetryPolicy policy = new SkillRetryPolicy(45);
        assertThat(policy.maxRetries("any", FailureType.PERMISSION_DENIED)).isZero();
        assertThat(policy.maxRetries("any", FailureType.MISSING_PARAMETER)).isZero();
    }
}
