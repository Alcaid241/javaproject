package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.agent.perception.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.concurrent.ExecutorService;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserProfileInferenceServiceTest {
    @Test
    void recordsOnlyHighConfidenceProfileCandidates() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UserPreferenceService preferences = mock(UserPreferenceService.class);
        ExecutorService executor = mock(ExecutorService.class);
        UserProfileInferenceService service = new UserProfileInferenceService(
                jdbc, preferences, executor, 3, 0.7);
        PerceptionResult perception = new PerceptionResult(true, false, DomainType.BANK_ANNUAL_REPORT,
                IntentType.METRIC_QUERY, List.of("甲银行"), List.of(2024), List.of("净息差"),
                OutputFormat.TABLE, RiskLevel.NORMAL, List.of(), 0.9, "", null);

        service.observe(1L, perception);

        verify(jdbc, times(3)).update(anyString(), any(Object[].class));
    }
}
