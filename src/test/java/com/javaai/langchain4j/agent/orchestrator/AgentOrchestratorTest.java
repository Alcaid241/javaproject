package com.javaai.langchain4j.agent.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.perception.DomainType;
import com.javaai.langchain4j.agent.perception.IntentType;
import com.javaai.langchain4j.agent.perception.OutputFormat;
import com.javaai.langchain4j.agent.perception.PerceptionResult;
import com.javaai.langchain4j.agent.perception.RiskLevel;
import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.ExecutionPlan;
import com.javaai.langchain4j.agent.planning.TaskStatus;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillRegistry;
import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.agent.resilience.CircuitBreakerRegistry;
import com.javaai.langchain4j.agent.resilience.FailureClassifier;
import com.javaai.langchain4j.agent.resilience.SkillRetryPolicy;
import com.javaai.langchain4j.agent.task.AgentTaskEventBus;
import com.javaai.langchain4j.agent.task.AgentCancellationRegistry;
import com.javaai.langchain4j.agent.observability.AgentAuditService;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AgentOrchestratorTest {

    @Test
    void executesDependenciesAndRetriesRetryableFailure() {
        AtomicInteger attempts = new AtomicInteger();
        AgentSkill locate = skill("locate", TaskType.DOCUMENT_LOCATE,
                context -> SkillResult.success("located", Map.of(), List.of("doc")));
        AgentSkill answer = skill("answer", TaskType.ANSWER_GENERATE, context ->
                attempts.incrementAndGet() == 1
                        ? SkillResult.failure("temporary", true)
                        : SkillResult.success("ready", Map.of(), List.of("evidence")));
        AgentExecutionStore store = mock(AgentExecutionStore.class);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        AgentOrchestrator orchestrator = new AgentOrchestrator(
                new SkillRegistry(List.of(locate, answer)), store, new ObjectMapper(),
                new FailureClassifier(), new SkillRetryPolicy(5),
                new CircuitBreakerRegistry(), executor, new AgentTaskEventBus(),
                new AgentCancellationRegistry(), mock(AgentAuditService.class)
        );
        ExecutionPlan plan = new ExecutionPlan("plan", "goal", List.of(
                task("step-1", TaskType.DOCUMENT_LOCATE, "locate", List.of(), 0),
                task("step-2", TaskType.ANSWER_GENERATE, "answer", List.of("step-1"), 1)
        ), "TEST", LocalDateTime.now());

        AgentExecutionResult result = orchestrator.execute(
                plan, 1L, 10L, "question", perception(),
                new MetricNormalizationResult(List.of(), List.of(), List.of(), List.of())
        );

        assertEquals(ExecutionStatus.COMPLETED, result.status());
        assertEquals(2, result.completedSteps());
        assertEquals(2, attempts.get());
        assertTrue(orchestrator.answerContext(result).contains("evidence"));
        verify(store).create(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(10L), org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.eq("question"), org.mockito.ArgumentMatchers.eq(plan));
        executor.shutdownNow();
    }

    @Test
    void switchesRetrievalStrategyAfterFailedObservation() {
        AtomicInteger semanticCalls = new AtomicInteger();
        AgentSkill graph = skill("knowledge.graph.query", TaskType.GRAPH_QUERY,
                context -> SkillResult.failure("empty retrieval", false));
        AgentSkill semantic = skill("knowledge.semantic.search", TaskType.SEMANTIC_SEARCH,
                context -> {
                    semanticCalls.incrementAndGet();
                    return SkillResult.success("semantic evidence", Map.of(), List.of("chunk-1"));
                });
        AgentSkill answer = skill("answer", TaskType.ANSWER_GENERATE,
                context -> SkillResult.success("ready", Map.of(), List.of()));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        AgentOrchestrator orchestrator = new AgentOrchestrator(
                new SkillRegistry(List.of(graph, semantic, answer)), mock(AgentExecutionStore.class),
                new ObjectMapper(), new FailureClassifier(), new SkillRetryPolicy(0),
                new CircuitBreakerRegistry(), executor, new AgentTaskEventBus(),
                new AgentCancellationRegistry(), mock(AgentAuditService.class));
        ExecutionPlan plan = new ExecutionPlan("plan", "goal", List.of(
                task("step-1", TaskType.GRAPH_QUERY, "knowledge.graph.query", List.of(), 0),
                task("step-2", TaskType.ANSWER_GENERATE, "answer", List.of("step-1"), 0)
        ), "TEST", LocalDateTime.now());

        AgentExecutionResult result = orchestrator.execute(plan, 1L, 10L, "question",
                perception(), new MetricNormalizationResult(List.of(), List.of(), List.of(), List.of()));

        assertEquals(ExecutionStatus.COMPLETED, result.status());
        assertEquals(1, semanticCalls.get());
        assertTrue(result.observations().get("step-1").success());
        assertTrue(result.observations().containsKey("step-1-react-2"));
        executor.shutdownNow();
    }

    private AgentSkill skill(
            String id,
            TaskType type,
            java.util.function.Function<SkillContext, SkillResult> execution
    ) {
        return new AgentSkill() {
            public String id() { return id; }
            public String description() { return id; }
            public TaskType taskType() { return type; }
            public SkillResult execute(AtomicTask task, SkillContext context) {
                return execution.apply(context);
            }
        };
    }

    private AtomicTask task(String id, TaskType type, String skill, List<String> dependencies, int retries) {
        return new AtomicTask(id, type, id, Map.of(), dependencies, skill, retries,
                true, "ok", TaskStatus.PENDING);
    }

    private PerceptionResult perception() {
        return new PerceptionResult(true, false, DomainType.BANK_ANNUAL_REPORT,
                IntentType.METRIC_QUERY, List.of(), List.of(), List.of(),
                OutputFormat.DEFAULT, RiskLevel.NORMAL, List.of(), 0.9, "test", null);
    }
}
