package com.javaai.langchain4j.memory;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ContextCompressionTest {
    @Test
    void estimatesTokensOnBackendAndRetainsTaskKeys() {
        ContextBudgetManager budget = new ContextBudgetManager(1000, 0.8);
        TaskSummaryService service = new TaskSummaryService(budget);
        ConversationSummary summary = new ConversationSummary(1L, 2L, "比较两家银行风险",
                List.of("工商银行", "建设银行"), List.of(2024), List.of("不良贷款率"),
                List.of("已找到指标"), List.of("工商银行2024年报第10页"),
                List.of("step-1"), List.of("step-2"), "TABLE", 0, LocalDateTime.now());

        String rendered = service.render(summary);

        assertThat(budget.estimateTokens(rendered)).isPositive();
        assertThat(rendered).contains("工商银行", "2024", "不良贷款率", "step-2");
    }

    @Test
    void triggersCompressionAtConfiguredThreshold() {
        ContextBudgetManager budget = new ContextBudgetManager(1000, 0.8);
        assertThat(budget.shouldCompress("银".repeat(1200))).isTrue();
    }
}
