package com.javaai.langchain4j.knowledge.skill;

import com.javaai.langchain4j.knowledge.annualreport.AnnualReportMetricCandidateStore;
import com.javaai.langchain4j.knowledge.annualreport.ValidatedMetricCandidate;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AnnualReportMetricCandidateStoreTest {
    @Test void replacesPreviousSnapshotAndPersistsEveryValidationOutcome() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AnnualReportMetricCandidateStore store = new AnnualReportMetricCandidateStore(jdbc, new ObjectMapper());
        var candidate = new ValidatedMetricCandidate("OPERATING_REVENUE", "营业收入", "100亿元",
                "亿元", new BigDecimal("10000000000"), "元", 2025, "GROUP",
                "AMOUNT", "STANDARD", "BOUND", "ANNUAL", 42,
                "本集团营业收入100亿元", "OCR", ValidatedMetricCandidate.Status.CONFLICT,
                List.of("VALUE_CONFLICT"));

        store.replace(UUID.randomUUID(), 7L, List.of(candidate));

        verify(jdbc, times(2)).update(anyString(), any(Object[].class));
    }
}
