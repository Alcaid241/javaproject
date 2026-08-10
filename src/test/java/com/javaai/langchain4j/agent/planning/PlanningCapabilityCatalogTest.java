package com.javaai.langchain4j.agent.planning;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlanningCapabilityCatalogTest {
    @Test void keepsOriginalQuestionTimeMetricExtractionSkill() {
        PlanningCapabilityCatalog catalog = new PlanningCapabilityCatalog();

        assertEquals("finance.metric.extract", catalog.skillFor(TaskType.METRIC_EXTRACT));
    }
}
