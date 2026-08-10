package com.javaai.langchain4j.contract;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.javaai.langchain4j.memory.ConversationSummary;
import com.javaai.langchain4j.memory.WorkingContext;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ContractSerializationTest {
    private final ObjectMapper objectMapper = JsonMapper.builder().findAndAddModules().build();

    @Test
    void roundTripsVersionedRedisWorkingContext() throws Exception {
        ConversationSummary summary = new ConversationSummary(10L, 20L, "分析净息差",
                List.of("示例银行"), List.of(2024), List.of("净息差"), List.of(), List.of(),
                List.of("step-1"), List.of(), "TABLE", 120, LocalDateTime.now());
        WorkingContext context = new WorkingContext(10L, 20L, summary,
                List.of("指标口径已经确认"), List.of(), 120, 3, LocalDateTime.now());

        String json = objectMapper.writeValueAsString(context);
        WorkingContext restored = objectMapper.readValue(json, WorkingContext.class);

        assertThat(json).contains("contractVersion");
        assertThat(restored.contextVersion()).isEqualTo(3);
        assertThat(restored.pinnedFacts()).containsExactly("指标口径已经确认");
    }
}
