package com.javaai.langchain4j.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class FinancialCalculatorMcpToolTest {
    @Test void calculatesArithmeticMeanOfYearOverYearRates() throws Exception {
        FinancialCalculatorMcpTool tool = new FinancialCalculatorMcpTool(new ObjectMapper());
        McpToolResult result = tool.call(new McpToolRequest("growth", "test", 3, Map.of(
                "operation", "average_growth_rate", "series", List.of(
                        Map.of("year", 2022, "value", 100D),
                        Map.of("year", 2023, "value", 110D),
                        Map.of("year", 2024, "value", 132D)))));
        assertTrue(result.success());
        Map<?,?> output = new ObjectMapper().readValue(result.content(), Map.class);
        assertEquals(0.15D, ((Number) output.get("result")).doubleValue(), 0.000001);
        assertEquals("arithmetic_mean_of_year_over_year_rates", output.get("method"));
    }

    @Test void rejectsZeroBaseInsteadOfInventingGrowthRate() {
        FinancialCalculatorMcpTool tool = new FinancialCalculatorMcpTool(new ObjectMapper());
        McpToolResult result = tool.call(new McpToolRequest("growth", "test", 2, Map.of(
                "operation", "average_growth_rate", "series", List.of(
                        Map.of("year", 2023, "value", 0D), Map.of("year", 2024, "value", 10D)))));
        assertFalse(result.success());
        assertTrue(result.error().contains("zero base"));
    }
}
