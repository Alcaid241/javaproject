/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.observability.AgentAuditService;
import com.javaai.langchain4j.agent.perception.PerceptionResult;
import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.ExecutionPlan;
import com.javaai.langchain4j.agent.resilience.*;
import com.javaai.langchain4j.agent.skill.*;
import com.javaai.langchain4j.agent.task.*;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 根据执行计划调度 Agent Skill 的核心编排器。
 *
 * <p>编排器维护步骤状态和 observation，应用超时、重试、熔断及取消策略，并通过 ReAct 决策决定继续执行、调整动作或结束任务。它只负责执行控制，不负责生成最终面向用户的回答。
 */
@Service
public class AgentOrchestrator {
  private static final Logger log = LoggerFactory.getLogger(AgentOrchestrator.class);
  private final SkillRegistry skillRegistry;
  private final AgentExecutionStore executionStore;
  private final ObjectMapper objectMapper;
  private final FailureClassifier failureClassifier;
  private final SkillRetryPolicy retryPolicy;
  private final CircuitBreakerRegistry circuitBreakers;
  private final ExecutorService skillExecutionExecutor;
  private final AgentTaskEventBus eventBus;
  private final AgentCancellationRegistry cancellations;
  private final AgentAuditService audit;
  private final ReactExecutionPolicy reactPolicy;
  private final ReactDecisionEngine reactDecisions;

  @Autowired
  public AgentOrchestrator(
      SkillRegistry skillRegistry,
      AgentExecutionStore executionStore,
      ObjectMapper objectMapper,
      FailureClassifier failureClassifier,
      SkillRetryPolicy retryPolicy,
      CircuitBreakerRegistry circuitBreakers,
      @Qualifier("skillExecutionExecutor") ExecutorService skillExecutionExecutor,
      AgentTaskEventBus eventBus,
      AgentCancellationRegistry cancellations,
      AgentAuditService audit,
      ReactExecutionPolicy reactPolicy,
      ReactDecisionEngine reactDecisions) {
    this.skillRegistry = skillRegistry;
    this.executionStore = executionStore;
    this.objectMapper = objectMapper;
    this.failureClassifier = failureClassifier;
    this.retryPolicy = retryPolicy;
    this.circuitBreakers = circuitBreakers;
    this.skillExecutionExecutor = skillExecutionExecutor;
    this.eventBus = eventBus;
    this.cancellations = cancellations;
    this.audit = audit;
    this.reactPolicy = reactPolicy;
    this.reactDecisions = reactDecisions;
  }

  /** Compatibility constructor for existing integrations and focused unit tests. */
  public AgentOrchestrator(
      SkillRegistry skillRegistry,
      AgentExecutionStore executionStore,
      ObjectMapper objectMapper,
      FailureClassifier failureClassifier,
      SkillRetryPolicy retryPolicy,
      CircuitBreakerRegistry circuitBreakers,
      ExecutorService skillExecutionExecutor,
      AgentTaskEventBus eventBus,
      AgentCancellationRegistry cancellations,
      AgentAuditService audit) {
    this(
        skillRegistry,
        executionStore,
        objectMapper,
        failureClassifier,
        retryPolicy,
        circuitBreakers,
        skillExecutionExecutor,
        eventBus,
        cancellations,
        audit,
        ReactExecutionPolicy.defaults(),
        new ReactDecisionEngine(skillRegistry));
  }

  public AgentExecutionResult execute(
      ExecutionPlan plan,
      Long userId,
      Long conversationId,
      String userMessage,
      PerceptionResult perception,
      MetricNormalizationResult metrics) {
    return execute(
        UUID.randomUUID().toString(),
        plan,
        userId,
        conversationId,
        userMessage,
        perception,
        metrics);
  }

  public AgentExecutionResult execute(
      String executionId,
      ExecutionPlan plan,
      Long userId,
      Long conversationId,
      String userMessage,
      PerceptionResult perception,
      MetricNormalizationResult metrics) {
    Map<String, SkillResult> observations = new LinkedHashMap<>();
    int completed = 0;
    int toolCalls = 0;
    int estimatedTokens = estimateTokens(userMessage);
    long deadlineNanos = System.nanoTime() + reactPolicy.maxDuration().toNanos();
    if (!executionStore.exists(executionId))
      executionStore.create(executionId, conversationId, userId, userMessage, plan);
    eventBus.publish(
        AgentTaskEvent.of(
            executionId,
            AgentEventType.PLAN_CREATED,
            null,
            "执行计划已创建",
            Map.of("totalSteps", plan.steps().size())));

    for (AtomicTask task : plan.steps()) {
      String budgetFailure = budgetFailure(toolCalls, estimatedTokens, deadlineNanos);
      if (budgetFailure != null) {
        eventBus.publish(
            AgentTaskEvent.of(
                executionId,
                AgentEventType.BUDGET_EXHAUSTED,
                task.id(),
                budgetFailure,
                Map.of("toolCalls", toolCalls, "estimatedTokens", estimatedTokens)));
        return finish(
            executionId,
            completed == 0 ? ExecutionStatus.FAILED : ExecutionStatus.PARTIAL,
            completed,
            plan,
            observations,
            budgetFailure);
      }
      if (cancellations.isCancelled(executionId)) {
        executionStore.cancel(executionId);
        eventBus.publish(
            AgentTaskEvent.of(
                executionId, AgentEventType.TASK_CANCELLED, task.id(), "任务已取消", Map.of()));
        return new AgentExecutionResult(
            executionId,
            ExecutionStatus.CANCELLED,
            completed,
            plan.steps().size(),
            observations,
            "任务已取消");
      }
      executionStore.markRunning(executionId, task.id(), completed);
      eventBus.publish(
          AgentTaskEvent.of(
              executionId,
              AgentEventType.STEP_STARTED,
              task.id(),
              task.description(),
              Map.of("skillId", task.skillId())));
      SkillResult dependencyFailure = dependencyFailure(task, observations);
      if (dependencyFailure != null) {
        observations.put(task.id(), dependencyFailure);
        if (task.required())
          return finish(
              executionId,
              ExecutionStatus.FAILED,
              completed,
              plan,
              observations,
              dependencyFailure.error());
        continue;
      }

      AgentSkill skill;
      try {
        skill = skillRegistry.require(task.skillId());
        if (skill.taskType() != task.type())
          throw new IllegalStateException("Skill任务类型不匹配：" + task.skillId());
      } catch (Exception exception) {
        SkillResult failure = SkillResult.failure(exception.getMessage(), false);
        observations.put(task.id(), failure);
        return finish(
            executionId,
            ExecutionStatus.FAILED,
            completed,
            plan,
            observations,
            exception.getMessage());
      }

      eventBus.publish(
          AgentTaskEvent.of(
              executionId,
              AgentEventType.STEP_REASONING,
              task.id(),
              reasoningSummary(task, skill, observations),
              Map.of(
                  "skillId", skill.id(),
                  "skillVersion", skill.version(),
                  "skillCategory", skill.category(),
                  "taskType", task.type().name(),
                  "dependencies", task.dependencies())));

      long stepStartedNanos = System.nanoTime();
      SkillResult result =
          executeStep(
              executionId,
              task,
              skill,
              userId,
              conversationId,
              userMessage,
              perception,
              metrics,
              observations);
      long stepDurationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - stepStartedNanos);
      toolCalls++;
      estimatedTokens += estimateTokens(result.summary()) + estimateTokens(result.error());
      observations.put(task.id(), result);
      publishObservation(executionId, task, result, toolCalls, estimatedTokens, stepDurationMs);
      ReactDecision decision = reactDecisions.decide(task, result);
      eventBus.publish(
          AgentTaskEvent.of(
              executionId,
              AgentEventType.REACT_THOUGHT,
              task.id(),
              decision.thought(),
              Map.of("round", 1)));
      eventBus.publish(
          AgentTaskEvent.of(
              executionId,
              AgentEventType.REACT_ACTION,
              task.id(),
              decision.action().name(),
              Map.of("round", 1)));

      if (!result.success() && decision.action() == ReactAction.RETRY_ALTERNATE) {
        budgetFailure = budgetFailure(toolCalls, estimatedTokens, deadlineNanos);
        if (budgetFailure != null) {
          eventBus.publish(
              AgentTaskEvent.of(
                  executionId,
                  AgentEventType.BUDGET_EXHAUSTED,
                  task.id(),
                  budgetFailure,
                  Map.of("toolCalls", toolCalls, "estimatedTokens", estimatedTokens)));
          return finish(
              executionId,
              completed == 0 ? ExecutionStatus.FAILED : ExecutionStatus.PARTIAL,
              completed,
              plan,
              observations,
              budgetFailure);
        }
        AtomicTask alternate = alternateTask(task, decision);
        eventBus.publish(
            AgentTaskEvent.of(
                executionId,
                AgentEventType.PLAN_REVISED,
                alternate.id(),
                decision.thought(),
                Map.of(
                    "replaces",
                    task.id(),
                    "skillId",
                    alternate.skillId(),
                    "taskType",
                    alternate.type().name())));
        AgentSkill alternateSkill = skillRegistry.require(alternate.skillId());
        long alternateStartedNanos = System.nanoTime();
        result =
            executeStep(
                executionId,
                alternate,
                alternateSkill,
                userId,
                conversationId,
                userMessage,
                perception,
                metrics,
                observations);
        long alternateDurationMs =
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - alternateStartedNanos);
        stepDurationMs += alternateDurationMs;
        toolCalls++;
        estimatedTokens += estimateTokens(result.summary()) + estimateTokens(result.error());
        observations.put(alternate.id(), result);
        publishObservation(
            executionId, alternate, result, toolCalls, estimatedTokens, alternateDurationMs);
        if (result.success()) observations.put(task.id(), result);
        decision = reactDecisions.decide(alternate, result);
        eventBus.publish(
            AgentTaskEvent.of(
                executionId,
                AgentEventType.REACT_THOUGHT,
                alternate.id(),
                decision.thought(),
                Map.of("round", 2)));
        eventBus.publish(
            AgentTaskEvent.of(
                executionId,
                AgentEventType.REACT_ACTION,
                alternate.id(),
                decision.action().name(),
                Map.of("round", 2)));
      }
      if (result.success()) {
        completed++;
        eventBus.publish(
            AgentTaskEvent.of(
                executionId,
                AgentEventType.SKILL_COMPLETED,
                task.id(),
                result.summary(),
                Map.of(
                    "skillId", skill.id(),
                    "skillVersion", skill.version(),
                    "skillCategory", skill.category(),
                    "taskType", task.type().name(),
                    "evidenceCount", result.evidence().size(),
                    "durationMs", stepDurationMs,
                    "estimatedTokens", estimatedTokens)));
        continue;
      }
      eventBus.publish(
          AgentTaskEvent.of(
              executionId,
              AgentEventType.STEP_FAILED,
              task.id(),
              friendlyFailure(result.error()),
              Map.of("skillId", skill.id())));
      if (task.required())
        return finish(
            executionId,
            ExecutionStatus.FAILED,
            completed,
            plan,
            observations,
            friendlyFailure(result.error()));
    }
    ExecutionStatus status =
        completed == plan.steps().size() ? ExecutionStatus.COMPLETED : ExecutionStatus.PARTIAL;
    if (cancellations.isCancelled(executionId)) {
      executionStore.cancel(executionId);
      return new AgentExecutionResult(
          executionId,
          ExecutionStatus.CANCELLED,
          completed,
          plan.steps().size(),
          observations,
          "任务已取消");
    }
    return finish(executionId, status, completed, plan, observations, null);
  }

  private SkillResult executeStep(
      String executionId,
      AtomicTask task,
      AgentSkill skill,
      Long userId,
      Long conversationId,
      String userMessage,
      PerceptionResult perception,
      MetricNormalizationResult metrics,
      Map<String, SkillResult> observations) {
    SkillResult result = SkillResult.failure("Skill尚未执行", false);
    for (int attempt = 1; attempt <= 3; attempt++) {
      long attemptStarted = System.nanoTime();
      long rowId = executionStore.startStep(executionId, task, attempt);
      Throwable failure = null;
      try {
        String message =
            attempt > 1 && skill.id().startsWith("knowledge.")
                ? rewriteQuery(userMessage, perception)
                : userMessage;
        result =
            executeProtected(
                skill,
                task,
                new SkillContext(
                    executionId,
                    userId,
                    conversationId,
                    message,
                    perception,
                    metrics,
                    observations));
        if (result == null) result = SkillResult.failure("Skill返回为空", false);
      } catch (Throwable throwable) {
        failure = unwrap(throwable);
        result = SkillResult.failure(readableMessage(failure), true);
      }

      FailureType type = failureClassifier.classify(failure, result);
      int maxRetries = retryPolicy.maxRetries(skill.id(), type);
      boolean retry = attempt <= maxRetries;
      if (type == FailureType.EMPTY_RETRIEVAL && retry)
        result = SkillResult.failure("检索结果为空，将改写查询后重试", true);
      executionStore.finishStep(rowId, result);
      audit.skill(
          executionId,
          task.id(),
          skill.id(),
          skill.version(),
          task.description(),
          attempt,
          TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - attemptStarted),
          result,
          retry ? retryReason(type, result.error()) : null);
      if (result.success() || !retry) return result;

      log.warn(
          "Agent步骤重试: executionId={}, stepId={}, skillId={}, attempt={}, reason={}",
          executionId,
          task.id(),
          skill.id(),
          attempt,
          retryReason(type, result.error()));
      eventBus.publish(
          AgentTaskEvent.of(
              executionId,
              AgentEventType.STEP_RETRYING,
              task.id(),
              retryReason(type, result.error()),
              Map.of("attempt", attempt)));
      pause(retryPolicy.backoffMillis(type, attempt));
    }
    return result;
  }

  private AtomicTask alternateTask(AtomicTask original, ReactDecision decision) {
    return new AtomicTask(
        original.id() + "-react-2",
        decision.alternateType(),
        "Alternate evidence path for: " + original.description(),
        original.input(),
        original.dependencies(),
        decision.alternateSkillId(),
        original.maxRetries(),
        original.required(),
        original.acceptanceCriteria(),
        com.javaai.langchain4j.agent.planning.TaskStatus.PENDING);
  }

  private void publishObservation(
      String executionId,
      AtomicTask task,
      SkillResult result,
      int toolCalls,
      int estimatedTokens,
      long durationMs) {
    eventBus.publish(
        AgentTaskEvent.of(
            executionId,
            AgentEventType.REACT_OBSERVATION,
            task.id(),
            result.success() ? result.summary() : friendlyFailure(result.error()),
            Map.of(
                "success",
                result.success(),
                "evidenceCount",
                result.evidence().size(),
                "toolCalls",
                toolCalls,
                "estimatedTokens",
                estimatedTokens,
                "durationMs",
                durationMs)));
  }

  private String budgetFailure(int toolCalls, int estimatedTokens, long deadlineNanos) {
    if (toolCalls >= reactPolicy.maxToolCalls()) return "ReAct tool-call budget exhausted";
    if (estimatedTokens >= reactPolicy.maxEstimatedTokens()) return "ReAct token budget exhausted";
    if (System.nanoTime() >= deadlineNanos) return "ReAct execution deadline exceeded";
    return null;
  }

  private int estimateTokens(String value) {
    return value == null ? 0 : Math.max(1, (value.length() + 3) / 4);
  }

  private SkillResult executeProtected(AgentSkill skill, AtomicTask task, SkillContext context)
      throws Exception {
    var breaker = circuitBreakers.forSkill(skill.id());
    if (!breaker.tryAcquirePermission())
      throw CallNotPermittedException.createCallNotPermittedException(breaker);
    long started = System.nanoTime();
    Future<SkillResult> future = skillExecutionExecutor.submit(() -> skill.execute(task, context));
    try {
      SkillResult result =
          future.get(retryPolicy.timeout(skill.id()).toMillis(), TimeUnit.MILLISECONDS);
      if (result != null && result.success())
        breaker.onSuccess(System.nanoTime() - started, TimeUnit.NANOSECONDS);
      else
        breaker.onError(
            System.nanoTime() - started,
            TimeUnit.NANOSECONDS,
            new IllegalStateException(result == null ? "empty result" : result.error()));
      return result;
    } catch (TimeoutException timeout) {
      future.cancel(true);
      breaker.onError(System.nanoTime() - started, TimeUnit.NANOSECONDS, timeout);
      throw timeout;
    } catch (ExecutionException execution) {
      Throwable cause = unwrap(execution);
      breaker.onError(System.nanoTime() - started, TimeUnit.NANOSECONDS, cause);
      if (cause instanceof Exception exception) throw exception;
      throw new IllegalStateException(cause);
    }
  }

  public String answerContext(AgentExecutionResult result) {
    Map<String, Object> context = new LinkedHashMap<>();
    context.put("executionId", result.executionId());
    context.put("status", result.status());
    context.put("completedSteps", result.completedSteps());
    context.put("totalSteps", result.totalSteps());
    context.put("error", result.error());
    List<Map<String, Object>> steps = new ArrayList<>();
    List<String> evidence = new ArrayList<>();
    result
        .observations()
        .forEach(
            (stepId, observation) -> {
              if (steps.size() < 8
                  && (observation.success()
                      || (observation.error() != null && !observation.error().isBlank()))) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("stepId", stepId);
                item.put("success", observation.success());
                if (observation.data() != null && !observation.data().isEmpty()) {
                  item.put("data", observation.data());
                }
                if (!observation.success()) item.put("error", observation.error());
                steps.add(item);
              }
              observation.evidence().stream().map(this::truncate).forEach(evidence::add);
            });
    context.put("steps", steps);
    context.put("evidence", evidence.stream().distinct().limit(12).toList());
    try {
      return objectMapper.writeValueAsString(context);
    } catch (Exception exception) {
      throw new IllegalStateException("无法生成Agent执行上下文", exception);
    }
  }

  private SkillResult dependencyFailure(AtomicTask task, Map<String, SkillResult> observations) {
    for (String dependency : task.dependencies()) {
      SkillResult result = observations.get(dependency);
      if (result == null || !result.success())
        return SkillResult.failure("依赖步骤未成功：" + dependency, false);
    }
    return null;
  }

  private String reasoningSummary(
      AtomicTask task, AgentSkill skill, Map<String, SkillResult> observations) {
    String dependencyState =
        task.dependencies().isEmpty()
            ? "无前置依赖"
            : "已获得 "
                + task.dependencies().stream()
                    .filter(id -> observations.get(id) != null && observations.get(id).success())
                    .count()
                + "/"
                + task.dependencies().size()
                + " 个前置结果";
    return "当前目标：" + task.description() + "；" + dependencyState + "；选用能力 " + skill.id() + " 执行。";
  }

  private AgentExecutionResult finish(
      String id,
      ExecutionStatus status,
      int completed,
      ExecutionPlan plan,
      Map<String, SkillResult> observations,
      String error) {
    executionStore.finish(id, status, completed, observations, error);
    return new AgentExecutionResult(
        id, status, completed, plan.steps().size(), observations, error);
  }

  private String rewriteQuery(String message, PerceptionResult perception) {
    return message
        + "；请使用银行全称、报告年份和标准指标同义词重新检索"
        + (perception.metrics().isEmpty() ? "" : "；指标：" + String.join("、", perception.metrics()));
  }

  private Throwable unwrap(Throwable error) {
    Throwable current = error;
    while (current.getCause() != null && current != current.getCause())
      current = current.getCause();
    return current;
  }

  private String retryReason(FailureType type, String error) {
    return switch (type) {
      case LLM_TIMEOUT -> "模型调用超时";
      case JSON_PARSE -> "JSON输出解析失败，尝试修复后重试";
      case NEO4J_CONNECTION -> "Neo4j连接暂时不可用";
      case EMPTY_RETRIEVAL -> "未检索到结果，改写查询";
      default -> error == null ? type.name() : error;
    };
  }

  private String friendlyFailure(String error) {
    if (error == null) return "任务执行失败，请稍后重试";
    String lower = error.toLowerCase(Locale.ROOT);
    if (lower.contains("circuitbreaker")) return "知识图谱服务暂时不可用，已停止继续请求，请稍后重试";
    if (lower.contains("timeout")) return "模型响应超时，已达到重试上限，请稍后重试或简化问题";
    if (lower.contains("access") || lower.contains("forbidden")) return "当前账号无权执行该操作";
    if (lower.contains("missing")
        || lower.contains("required parameter")
        || error.contains("参数缺失")
        || error.contains("不能为空")) return "缺少执行所需参数，请补充银行名称、年报年份或指标名称后重试";
    return error;
  }

  private String readableMessage(Throwable error) {
    String message = error == null ? null : error.getMessage();
    if (message == null || message.isBlank())
      message = error == null ? "未知错误" : error.getClass().getSimpleName();
    return message.length() > 500 ? message.substring(0, 500) : message;
  }

  private void pause(long millis) {
    try {
      if (millis > 0) Thread.sleep(millis);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private String truncate(String value) {
    if (value == null) return "";
    return value.length() > 1500 ? value.substring(0, 1500) + "…" : value;
  }
}
