package com.javaai.langchain4j.knowledge.validation;

import com.javaai.langchain4j.agent.orchestrator.AgentExecutionResult;
import com.javaai.langchain4j.agent.orchestrator.ExecutionStatus;
import com.javaai.langchain4j.agent.skill.SkillResult;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class AnswerValidationServiceTest {
    private final AnswerValidationService service = new AnswerValidationService();

    @Test
    void keepsSupportedNumericClaimAndRemovesUnsupportedClaim() {
        SkillResult retrieval = SkillResult.success("ok", Map.of(),
                List.of("来源文档：年报.pdf，不良贷款率为1.25%。"));
        AgentExecutionResult execution = new AgentExecutionResult("id", ExecutionStatus.COMPLETED,
                1, 1, Map.of("search", retrieval), null);

        var result = service.validate("不良贷款率为1.25%。拨备覆盖率为200%。", execution);

        assertThat(result.answer()).contains("1.25%");
        assertThat(result.answer()).doesNotContain("200%");
        assertThat(result.rejectedClaims()).isEqualTo(1);
    }
}
