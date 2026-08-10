package com.javaai.langchain4j;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import com.javaai.langchain4j.knowledge.annualreport.AnnualReportMetricCandidateStore;
import java.util.List;
import java.util.UUID;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class ApplicationContextSmokeTest {
    @Autowired AnnualReportMetricCandidateStore candidateStore;
    @Test void contextLoads() { }
    @Test void candidateStoreUsesJdbcTransactionManager() {
        candidateStore.replace(UUID.randomUUID(), 1L, List.of());
    }
}
