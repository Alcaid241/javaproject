package com.javaai.langchain4j.agent.skill.builtin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.perception.*;
import com.javaai.langchain4j.agent.planning.*;
import com.javaai.langchain4j.agent.skill.*;
import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import com.javaai.langchain4j.knowledge.repository.BankMetricSeriesRepository;
import com.javaai.langchain4j.mcp.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AverageGrowthRateWorkflowSkillTest {
    @Test void executesDatabaseToolAndSummaryWorkflow() {
        BankMetricSeriesRepository repository = mock(BankMetricSeriesRepository.class);
        when(repository.find(eq(7L), anyList(), anyList(), anyList())).thenReturn(List.of(
                new BankMetricPoint("A Bank", 2022, "REV", "Revenue", 100, "million", "e1", "a22.pdf"),
                new BankMetricPoint("A Bank", 2023, "REV", "Revenue", 110, "million", "e2", "a23.pdf"),
                new BankMetricPoint("A Bank", 2024, "REV", "Revenue", 132, "million", "e3", "a24.pdf")));
        FinancialCalculatorMcpTool calculator = new FinancialCalculatorMcpTool(new ObjectMapper());
        McpToolClient client = (name, request) -> calculator.call(request);
        AverageGrowthRateWorkflowSkill skill = new AverageGrowthRateWorkflowSkill(repository, client, new ObjectMapper());
        AtomicTask task = new AtomicTask("compare", TaskType.BANK_COMPARE, "compare growth",
                Map.of("banks", List.of("A Bank"), "years", List.of(2022,2023,2024),
                        "metricCodes", List.of("REV")), List.of(), skill.id(), 0, true, "calculated", TaskStatus.PENDING);
        PerceptionResult perception = new PerceptionResult(true,false,DomainType.RELATED_FINANCE,
                IntentType.TREND_ANALYSIS,List.of("A Bank"),List.of(2022,2023,2024),List.of("Revenue"),
                OutputFormat.DEFAULT,RiskLevel.NORMAL,List.of(),1,"test",null);
        SkillContext context = new SkillContext("exec",7L,9L,"question",perception,
                new MetricNormalizationResult(List.of(),List.of(),List.of(),List.of()),Map.of());

        SkillResult result = skill.execute(task, context);

        assertTrue(result.success());
        assertEquals(3, result.evidence().size());
        assertEquals(4, skill.manifest().workflow().size());
        List<?> comparisons = (List<?>) result.data().get("comparisons");
        assertEquals(0.15D, ((Number)((Map<?,?>)comparisons.get(0)).get("averageGrowthRate")).doubleValue(), 0.000001);
    }
}
