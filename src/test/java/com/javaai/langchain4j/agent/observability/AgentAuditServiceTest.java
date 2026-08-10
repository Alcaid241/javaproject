package com.javaai.langchain4j.agent.observability;
import com.javaai.langchain4j.memory.ContextBudgetManager;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
class AgentAuditServiceTest {
    @Test void redactsTokensAndLimitsLogLength() {
        AgentAuditService audit=new AgentAuditService(mock(JdbcTemplate.class),
                new ContextBudgetManager(8000,0.8),"qwen","v1");
        String clean=audit.sanitize("Bearer abcdefghijklmnopqrstuvwxyz sk-1234567890 " + "x".repeat(500));
        assertThat(clean).doesNotContain("abcdefghijklmnopqrstuvwxyz","sk-1234567890");
        assertThat(clean.length()).isLessThanOrEqualTo(301);
    }
}
