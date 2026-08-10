package com.javaai.langchain4j.agent.planning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.assistant.PlanningAssistant;
import com.javaai.langchain4j.agent.perception.DomainType;
import com.javaai.langchain4j.agent.perception.IntentType;
import com.javaai.langchain4j.agent.perception.OutputFormat;
import com.javaai.langchain4j.agent.perception.PerceptionResult;
import com.javaai.langchain4j.agent.perception.RiskLevel;
import com.javaai.langchain4j.agent.perception.GoalResolutionStatus;
import com.javaai.langchain4j.agent.perception.ResolvedConversationGoal;
import com.javaai.langchain4j.agent.perception.SlotOperation;
import com.javaai.langchain4j.agent.perception.SlotResolution;
import com.javaai.langchain4j.agent.perception.SlotSource;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizer;
import com.javaai.langchain4j.prompt.PromptRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import org.mockito.ArgumentCaptor;

class PlanningServiceTest {

    @Test
    void createsDeterministicFallbackForMetricComparison() {
        PlanningAssistant assistant = mock(PlanningAssistant.class);
        PromptRegistry promptRegistry = mock(PromptRegistry.class);
        when(promptRegistry.get("planning.task-planner")).thenReturn("planner");
        when(assistant.plan(anyString(), anyString())).thenThrow(new IllegalStateException("model unavailable"));
        PlanningService service = new PlanningService(
                assistant,
                new PlanningCapabilityCatalog(),
                promptRegistry,
                new ObjectMapper()
        );
        PerceptionResult perception = new PerceptionResult(
                true, false, DomainType.BANK_ANNUAL_REPORT, IntentType.METRIC_COMPARISON,
                List.of("工商银行", "建设银行"), List.of(2024), List.of("不良率"),
                OutputFormat.TABLE_AND_ANALYSIS, RiskLevel.NORMAL, List.of(),
                0.96, "银行指标对比", null
        );
        MetricNormalizer normalizer = new MetricNormalizer(new MetricDictionary(new ObjectMapper()));

        ExecutionPlan plan = service.plan(
                goal("比较工商银行和建设银行2024年不良率", perception, Map.of()),
                normalizer.normalize(perception.metrics()));

        assertEquals("DETERMINISTIC_FALLBACK", plan.generatedBy());
        assertEquals("knowledge.metric.lookup", plan.steps().get(0).skillId());
        assertEquals(
                List.of("工商银行", "建设银行"),
                plan.steps().get(0).input().get("comparisonTargets"));
        assertEquals(List.of("同口径对比"), plan.steps().get(0).input().get("analysisDimensions"));
        assertEquals(List.of(TaskType.GRAPH_QUERY),
                plan.steps().stream().map(AtomicTask::type).toList());
    }

    @Test
    void sendsOnlyTheBoundedResolvedGoalSnapshotToPlanner() throws Exception {
        PlanningAssistant assistant = mock(PlanningAssistant.class);
        PromptRegistry promptRegistry = mock(PromptRegistry.class);
        when(promptRegistry.get("planning.task-planner")).thenReturn("planner");
        when(assistant.plan(anyString(), anyString())).thenReturn("""
                {"goal":"比较两家银行","steps":[{"id":"step-1","type":"ANSWER_GENERATE",
                "description":"回答","input":{},"dependencies":[],"required":true}]}
                """);
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        PlanningService service = new PlanningService(
                assistant, new PlanningCapabilityCatalog(), promptRegistry, json);
        PerceptionResult perception = new PerceptionResult(
                true, false, DomainType.BANK_ANNUAL_REPORT, IntentType.METRIC_COMPARISON,
                List.of("工商银行", "建设银行"), List.of(2024), List.of("不良率"),
                OutputFormat.TABLE_AND_ANALYSIS, RiskLevel.NORMAL, List.of(),
                0.96, "DO_NOT_LEAK_HISTORY", "DO_NOT_LEAK_SUMMARY");
        Map<String, SlotResolution> slots = Map.of(
                "banks", new SlotResolution(
                        SlotOperation.INHERIT, SlotSource.RECENT_TURN,
                        perception.banks(), "DO_NOT_LEAK_SLOT_EVIDENCE"));
        ResolvedConversationGoal goal = goal("那就比较它们", perception, slots);

        service.plan(goal, new MetricNormalizer(new MetricDictionary(json)).normalize(perception.metrics()));

        ArgumentCaptor<String> context = ArgumentCaptor.forClass(String.class);
        verify(assistant).plan(anyString(), context.capture());
        String value = context.getValue();
        assertTrue(value.contains("planning-context/v1"));
        assertTrue(value.contains("那就比较它们"));
        assertTrue(value.contains("工商银行"));
        assertTrue(value.contains("RECENT_TURN"));
        assertTrue(!value.contains("DO_NOT_LEAK_HISTORY"));
        assertTrue(!value.contains("DO_NOT_LEAK_SUMMARY"));
        assertTrue(!value.contains("DO_NOT_LEAK_SLOT_EVIDENCE"));
    }

    @Test
    void createsMinimalDeterministicPlanForOneExactMetricWithoutCallingPlannerModel() {
        PlanningAssistant assistant = mock(PlanningAssistant.class);
        PromptRegistry promptRegistry = mock(PromptRegistry.class);
        ObjectMapper json = new ObjectMapper();
        PlanningService service = new PlanningService(
                assistant, new PlanningCapabilityCatalog(), promptRegistry, json);
        PerceptionResult perception = new PerceptionResult(
                true, false, DomainType.BANK_ANNUAL_REPORT, IntentType.METRIC_QUERY,
                List.of("平安银行"), List.of(2024), List.of("管理费用"),
                OutputFormat.DEFAULT, RiskLevel.NORMAL, List.of(),
                0.95, "继承年份和指标并替换银行", null);
        ResolvedConversationGoal goal = new ResolvedConversationGoal(
                "平安银行的也查下", perception.domain(), perception.intent(),
                perception.banks(), perception.years(), perception.metrics(),
                List.of(), List.of(), perception.outputFormat(), GoalResolutionStatus.RESOLVED,
                List.of(), List.of(), perception.confidence(), Map.of(), perception);

        ExecutionPlan plan = service.plan(
                goal, new MetricNormalizer(new MetricDictionary(json)).normalize(goal.metrics()));

        assertEquals("DETERMINISTIC_EXACT_METRIC", plan.generatedBy());
        assertEquals(List.of(TaskType.GRAPH_QUERY),
                plan.steps().stream().map(AtomicTask::type).toList());
        assertEquals("knowledge.metric.lookup", plan.steps().get(0).skillId());
        assertEquals(List.of("平安银行"), plan.steps().get(0).input().get("banks"));
        assertEquals(List.of(2024), plan.steps().get(0).input().get("years"));
        verifyNoInteractions(assistant);
    }

    private ResolvedConversationGoal goal(
            String currentRequest,
            PerceptionResult perception,
            Map<String, SlotResolution> slots) {
        return new ResolvedConversationGoal(
                currentRequest,
                perception.domain(),
                perception.intent(),
                perception.banks(),
                perception.years(),
                perception.metrics(),
                List.of("工商银行", "建设银行"),
                List.of("同口径对比"),
                perception.outputFormat(),
                GoalResolutionStatus.RESOLVED,
                List.of(),
                List.of(),
                perception.confidence(),
                slots,
                perception);
    }
}
