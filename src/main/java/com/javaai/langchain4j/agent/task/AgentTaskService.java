/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.agent.task;

import com.javaai.langchain4j.memory.store.RedisBackedChatMemoryStore;
import com.javaai.langchain4j.agent.observability.AgentAuditService;
import com.javaai.langchain4j.agent.clarification.GoalClarificationService;
import com.javaai.langchain4j.agent.clarification.PendingClarification;
import com.javaai.langchain4j.agent.clarification.PendingClarificationStore;
import com.javaai.langchain4j.agent.observability.SkillCandidate;
import com.javaai.langchain4j.agent.observability.SkillCandidateEvaluator;
import com.javaai.langchain4j.agent.orchestrator.*;
import com.javaai.langchain4j.agent.perception.*;
import com.javaai.langchain4j.agent.planning.*;
import com.javaai.langchain4j.agent.skill.builtin.ProfessionalMetricQuerySkill;
import com.javaai.langchain4j.agent.assistant.BankAnalysisAssistant;
import com.javaai.langchain4j.agent.assistant.GeneralChatAssistant;
import com.javaai.langchain4j.conversation.service.ConversationService;
import com.javaai.langchain4j.knowledge.metric.*;
import com.javaai.langchain4j.knowledge.service.MetricCandidateConfirmationService;
import com.javaai.langchain4j.knowledge.service.MetricCandidateResponseService;
import com.javaai.langchain4j.knowledge.validation.AnswerValidationService;
import com.javaai.langchain4j.memory.*;
import com.javaai.langchain4j.memory.ContextCompressionService;
import com.javaai.langchain4j.memory.UserProfileInferenceService;
import com.javaai.langchain4j.prompt.BankAgentPromptService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Agent 任务的应用层入口。
 *
 * <p>负责校验会话权限、执行请求感知与规划、异步启动编排流程，并在任务完成后统一处理回答 持久化、审计、上下文更新和用户偏好推断。具体技能的执行策略由 {@code
 * AgentOrchestrator} 负责，本类不直接实现领域技能。
 */
@Service
public class AgentTaskService {
  private static final Logger log = LoggerFactory.getLogger(AgentTaskService.class);
  private final ConversationService conversations;
  private final PerceptionService perceptionService;
  private final MetricNormalizer metricNormalizer;
  private final PlanningService planningService;
  private final AgentOrchestrator orchestrator;
  private final AgentExecutionStore store;
  private final AgentExecutionQueryService queryService;
  private final BankAnalysisAssistant agent;
  private final BankAgentPromptService prompts;
  private final AnswerValidationService answerValidator;
  private final ConversationContextService contexts;
  private final UserPreferenceService preferences;
  private final AgentTaskEventBus events;
  private final AgentCancellationRegistry cancellations;
  private final ExecutorService executor;
  private final AgentAuditService audit;
  private final GeneralChatAssistant generalChat;
  private final RedisBackedChatMemoryStore chatMemoryStore;
  private final ContextCompressionService contextCompression;
  private final UserProfileInferenceService profileInference;
  private final SkillCandidateEvaluator skillCandidates;
  private final MetricCandidateResponseService metricCandidateResponses;
  private final MetricCandidateConfirmationService metricCandidateConfirmations;
  private final ProfessionalMetricQuerySkill professionalMetricQuerySkill;
  private final PendingClarificationStore pendingClarifications;
  private final GoalClarificationService clarificationMessages;
  private final SemanticConversationContextService semanticContexts;

  public AgentTaskService(
      ConversationService conversations,
      PerceptionService perceptionService,
      MetricNormalizer metricNormalizer,
      PlanningService planningService,
      AgentOrchestrator orchestrator,
      AgentExecutionStore store,
      AgentExecutionQueryService queryService,
      BankAnalysisAssistant agent,
      BankAgentPromptService prompts,
      AnswerValidationService answerValidator,
      ConversationContextService contexts,
      UserPreferenceService preferences,
      AgentTaskEventBus events,
      AgentCancellationRegistry cancellations,
      @Qualifier("agentTaskExecutor") ExecutorService executor,
      AgentAuditService audit,
      GeneralChatAssistant generalChat,
      RedisBackedChatMemoryStore chatMemoryStore,
      ContextCompressionService contextCompression,
      UserProfileInferenceService profileInference,
      SkillCandidateEvaluator skillCandidates,
      MetricCandidateResponseService metricCandidateResponses,
      MetricCandidateConfirmationService metricCandidateConfirmations,
      ProfessionalMetricQuerySkill professionalMetricQuerySkill,
      PendingClarificationStore pendingClarifications,
      GoalClarificationService clarificationMessages,
      SemanticConversationContextService semanticContexts) {
    this.conversations = conversations;
    this.perceptionService = perceptionService;
    this.metricNormalizer = metricNormalizer;
    this.planningService = planningService;
    this.orchestrator = orchestrator;
    this.store = store;
    this.queryService = queryService;
    this.agent = agent;
    this.prompts = prompts;
    this.answerValidator = answerValidator;
    this.contexts = contexts;
    this.preferences = preferences;
    this.events = events;
    this.cancellations = cancellations;
    this.executor = executor;
    this.audit = audit;
    this.generalChat = generalChat;
    this.chatMemoryStore = chatMemoryStore;
    this.contextCompression = contextCompression;
    this.profileInference = profileInference;
    this.skillCandidates = skillCandidates;
    this.metricCandidateResponses = metricCandidateResponses;
    this.metricCandidateConfirmations = metricCandidateConfirmations;
    this.professionalMetricQuerySkill = professionalMetricQuerySkill;
    this.pendingClarifications = pendingClarifications;
    this.clarificationMessages = clarificationMessages;
    this.semanticContexts = semanticContexts;
  }

  public AgentTaskCreated create(Long userId, AgentTaskRequest request) {
    long requestStarted = System.nanoTime();
    if (request.memoryId() == null || request.message() == null || request.message().isBlank())
      throw new IllegalArgumentException("memoryId和message不能为空");
    conversations.requireOwnedConversation(request.memoryId(), userId);
    Optional<PendingClarification> pending =
        pendingClarifications.find(userId, request.memoryId());
    if (metricCandidateConfirmations.isConfirmationRequest(request.message())) {
      return createConfirmationTask(userId, request);
    }
    if (pending.isEmpty() && professionalMetricQuerySkill.matches(request.message())) {
      try {
        Optional<String> directAnswer =
            professionalMetricQuerySkill.execute(
                userId,
                request.memoryId(),
                new MetricQuery(
                    request.message(), List.of(), List.of(), List.of(), List.of()));
        if (directAnswer.isPresent()) {
          return createProfessionalMetricTask(userId, request, directAnswer.get());
        }
      } catch (RuntimeException error) {
        log.error(
            "专业指标硬路由执行失败，回退感知链路: memoryId={}, userId={}, reason={}",
            request.memoryId(),
            userId,
            readable(error),
            error);
      }
    }
    long perceptionStarted = System.nanoTime();
    SemanticConversationContext semanticContext =
        semanticContexts.get(request.memoryId(), userId);
    String conversationSummary = semanticContext.historySummary();
    if (pending.isPresent()) {
      conversationSummary =
          conversationSummary
              + "\n\n"
              + pendingClarifications.context(pending.get());
    }
    String conversationHistory = semanticContext.recentTurnsJson();
    PerceptionFunnelResult funnel =
        perceptionService.analyzeFunnel(
            request.message(), conversationSummary, conversationHistory);
    PerceptionResult perception = funnel.result();
    long perceptionMs = elapsedMillis(perceptionStarted);
    if (funnel.route() == RequestRoute.GENERAL_CHAT) {
      pendingClarifications.clear(userId, request.memoryId());
      return createGeneralChatTask(userId, request, perception, perceptionMs, funnel.stages());
    }
    if (funnel.route() == RequestRoute.DANGEROUS) {
      String response =
          perception.responseMessage() == null
              ? "该请求存在安全风险，无法为你执行。"
              : perception.responseMessage();
      return createDirectResponseTask(userId, request, "DANGEROUS", response);
    }
    if (funnel.goal() != null
        && funnel.goal().status() == GoalResolutionStatus.NEEDS_CLARIFICATION) {
      String response = clarificationMessages.message(funnel.goal(), null);
      pendingClarifications.save(userId, request.memoryId(), funnel.goal(), response);
      return createClarificationTask(userId, request, funnel.goal(), response);
    }
    MetricNormalizationResult metrics = metricNormalizer.normalize(perception.metrics());
    if (metrics.requiresClarification()) {
      String response =
          clarificationMessages.message(
              funnel.goal(), metricNormalizer.clarificationMessage(metrics));
      if (funnel.goal() != null) {
        pendingClarifications.save(userId, request.memoryId(), funnel.goal(), response);
      }
      return createClarificationTask(userId, request, funnel.goal(), response);
    }
    pendingClarifications.clear(userId, request.memoryId());
    long planningStarted = System.nanoTime();
    ExecutionPlan plan = planningService.plan(funnel.goal(), metrics);
    long planningMs = elapsedMillis(planningStarted);
    String taskId = UUID.randomUUID().toString();
    store.create(taskId, request.memoryId(), userId, request.message(), plan);
    RequestRoute route = funnel.route();
    events.publish(
        AgentTaskEvent.of(
            taskId,
            AgentEventType.TASK_CREATED,
            null,
            "请求路由完成：感知 " + perceptionMs + "ms，规划 " + planningMs + "ms",
            Map.of(
                "goal",
                plan.userGoal(),
                "route",
                route.name(),
                "perceptionMs",
                perceptionMs,
                "planningMs",
                planningMs,
                "semanticInputChars",
                conversationSummary.length() + conversationHistory.length() + request.message().length(),
                "semanticInputEstimatedTokens",
                estimateTokens(conversationSummary + conversationHistory + request.message()),
                "planSteps",
                plan.steps().size(),
                "planGeneratedBy",
                plan.generatedBy(),
                "perceptionStages",
                funnel.stages(),
                "requestSetupMs",
                elapsedMillis(requestStarted))));
    log.info(
        "Agent请求路由耗时: taskId={}, route={}, perceptionMs={}, planningMs={}, setupMs={}",
        taskId,
        route,
        perceptionMs,
        planningMs,
        elapsedMillis(requestStarted));
    executor.submit(() -> run(taskId, userId, request, perception, metrics, plan));
    return new AgentTaskCreated(taskId, ExecutionStatus.CREATED.name());
  }

  private AgentTaskCreated createClarificationTask(
      Long userId,
      AgentTaskRequest request,
      ResolvedConversationGoal goal,
      String response) {
    String taskId = UUID.randomUUID().toString();
    ExecutionPlan plan =
        new ExecutionPlan(
            UUID.randomUUID().toString(),
            request.message(),
            List.of(),
            "CLARIFICATION_REQUIRED",
            java.time.LocalDateTime.now());
    store.create(taskId, request.memoryId(), userId, request.message(), plan);
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("route", "CLARIFICATION");
    if (goal != null) {
      data.put("missingFields", goal.missingFields());
      data.put("ambiguities", goal.ambiguities());
      data.put("slotResolutions", goal.slotResolutions());
    }
    events.publish(
        AgentTaskEvent.of(
            taskId,
            AgentEventType.TASK_CREATED,
            null,
            "目标需要用户补充信息",
            data));
    executor.submit(
        () -> completeDirectResponseTask(taskId, userId, request, "CLARIFICATION", response));
    return new AgentTaskCreated(taskId, ExecutionStatus.CREATED.name());
  }

  private AgentTaskCreated createDirectResponseTask(
      Long userId, AgentTaskRequest request, String route, String response) {
    String taskId = UUID.randomUUID().toString();
    ExecutionPlan plan =
        new ExecutionPlan(
            UUID.randomUUID().toString(),
            request.message(),
            List.of(),
            route + "_DIRECT",
            java.time.LocalDateTime.now());
    store.create(taskId, request.memoryId(), userId, request.message(), plan);
    events.publish(
        AgentTaskEvent.of(
            taskId,
            AgentEventType.TASK_CREATED,
            null,
            "请求已完成直接路由",
            Map.of("route", route)));
    executor.submit(() -> completeDirectResponseTask(taskId, userId, request, route, response));
    return new AgentTaskCreated(taskId, ExecutionStatus.CREATED.name());
  }

  private void completeDirectResponseTask(
      String taskId, Long userId, AgentTaskRequest request, String route, String response) {
    try {
      if ("CLARIFICATION".equals(route)) {
        events.publish(
            AgentTaskEvent.of(
                taskId,
                AgentEventType.CLARIFICATION_REQUIRED,
                null,
                response,
                Map.of("route", route)));
      }
      publishAnswerChunk(taskId, response);
      chatMemoryStore.appendExchange(request.memoryId(), request.message(), response);
      store.finish(taskId, ExecutionStatus.COMPLETED, 0, Map.of(), null);
      store.saveFinalAnswer(taskId, response);
      scheduleCompressionAfterAnswer(request.memoryId(), userId);
      events.publish(
          AgentTaskEvent.of(
              taskId,
              AgentEventType.TASK_COMPLETED,
              null,
              "直接路由处理完成",
              Map.of("route", route)));
    } catch (Throwable error) {
      store.failTask(taskId, readable(error));
      events.publish(
          AgentTaskEvent.of(taskId, AgentEventType.STEP_FAILED, null, readable(error), Map.of()));
    } finally {
      events.complete(taskId);
      cancellations.clear(taskId);
    }
  }

  private AgentTaskCreated createConfirmationTask(Long userId, AgentTaskRequest request) {
    String taskId = UUID.randomUUID().toString();
    ExecutionPlan plan =
        new ExecutionPlan(
            UUID.randomUUID().toString(),
            "确认待写入知识图谱的指标候选",
            List.of(),
            "METRIC_CONFIRMATION_ROUTER",
            java.time.LocalDateTime.now());
    store.create(taskId, request.memoryId(), userId, request.message(), plan);
    events.publish(
        AgentTaskEvent.of(
            taskId,
            AgentEventType.TASK_CREATED,
            null,
            "已识别为指标候选确认指令",
            Map.of("route", "METRIC_CONFIRMATION")));
    executor.submit(() -> runConfirmation(taskId, userId, request));
    return new AgentTaskCreated(taskId, ExecutionStatus.CREATED.name());
  }

  private AgentTaskCreated createProfessionalMetricTask(
      Long userId, AgentTaskRequest request, String response) {
    String taskId = UUID.randomUUID().toString();
    ExecutionPlan plan =
        new ExecutionPlan(
            UUID.randomUUID().toString(),
            "专业指标快速查询",
            List.of(),
            "PROFESSIONAL_METRIC_HARD_ROUTE",
            java.time.LocalDateTime.now());
    store.create(taskId, request.memoryId(), userId, request.message(), plan);
    events.publish(
        AgentTaskEvent.of(
            taskId,
            AgentEventType.TASK_CREATED,
            null,
            "已命中专业指标硬路由",
            Map.of("route", "PROFESSIONAL_METRIC_HARD_ROUTE")));
    executor.submit(() -> completeProfessionalMetricTask(taskId, userId, request, response));
    return new AgentTaskCreated(taskId, ExecutionStatus.CREATED.name());
  }

  private AgentTaskCreated createGeneralChatTask(
      Long userId,
      AgentTaskRequest request,
      PerceptionResult perception,
      long perceptionMs,
      Object perceptionStages) {
    String taskId = UUID.randomUUID().toString();
    ExecutionPlan plan =
        new ExecutionPlan(
            UUID.randomUUID().toString(),
            request.message(),
            List.of(),
            "GENERAL_CHAT_DIRECT",
            java.time.LocalDateTime.now());
    store.create(taskId, request.memoryId(), userId, request.message(), plan);
    events.publish(
        AgentTaskEvent.of(
            taskId,
            AgentEventType.TASK_CREATED,
            null,
            "普通问答直接路由完成",
            Map.of(
                "route",
                RequestRoute.GENERAL_CHAT.name(),
                "perceptionMs",
                perceptionMs,
                "perceptionStages",
                perceptionStages)));
    executor.submit(() -> runGeneralChat(taskId, userId, request, perception));
    return new AgentTaskCreated(taskId, ExecutionStatus.CREATED.name());
  }

  private void runGeneralChat(
      String taskId, Long userId, AgentTaskRequest request, PerceptionResult perception) {
    try {
      events.publish(
          AgentTaskEvent.of(
              taskId,
              AgentEventType.ANSWER_GENERATING,
              null,
              "正在回答常规问题",
              Map.of("route", RequestRoute.GENERAL_CHAT.name())));
      String chatContext = contexts.contextFor(request.memoryId(), userId);
      String answer =
          generalChat
              .chat(
                  request.memoryId(),
                  prompts.generalChatPrompt(
                      LocalDate.now(ZoneId.of("Asia/Shanghai")).toString(), chatContext),
                  request.message())
              .doOnNext(chunk -> publishAnswerChunk(taskId, chunk))
              .collectList()
              .map(parts -> String.join("", parts))
              .block();
      String response = answer == null ? "" : answer;
      store.finish(taskId, ExecutionStatus.COMPLETED, 0, Map.of(), null);
      store.saveFinalAnswer(taskId, response);
      profileInference.observeAsync(userId, perception);
      scheduleCompressionAfterAnswer(request.memoryId(), userId);
      events.publish(
          AgentTaskEvent.of(
              taskId,
              AgentEventType.TASK_COMPLETED,
              null,
              "普通问答完成",
              Map.of("route", RequestRoute.GENERAL_CHAT.name())));
    } catch (Throwable error) {
      store.failTask(taskId, readable(error));
      events.publish(
          AgentTaskEvent.of(taskId, AgentEventType.STEP_FAILED, null, readable(error), Map.of()));
    } finally {
      events.complete(taskId);
      cancellations.clear(taskId);
    }
  }

  private void completeProfessionalMetricTask(
      String taskId, Long userId, AgentTaskRequest request, String response) {
    try {
      publishAnswerChunk(taskId, response);
      chatMemoryStore.appendExchange(request.memoryId(), request.message(), response);
      store.finish(taskId, ExecutionStatus.COMPLETED, 0, Map.of(), null);
      store.saveFinalAnswer(taskId, response);
      scheduleCompressionAfterAnswer(request.memoryId(), userId);
      events.publish(
          AgentTaskEvent.of(
              taskId,
              AgentEventType.TASK_COMPLETED,
              null,
              "专业指标快速查询完成",
              Map.of("route", "PROFESSIONAL_METRIC_HARD_ROUTE")));
    } catch (Throwable error) {
      store.failTask(taskId, readable(error));
      events.publish(
          AgentTaskEvent.of(taskId, AgentEventType.STEP_FAILED, null, readable(error), Map.of()));
    } finally {
      events.complete(taskId);
      cancellations.clear(taskId);
    }
  }

  private void runConfirmation(String taskId, Long userId, AgentTaskRequest request) {
    try {
      String response =
          metricCandidateConfirmations
              .confirmIfRequested(userId, request.memoryId(), request.message())
              .orElse("未识别到有效的指标候选确认指令。");
      completeConfirmationTask(taskId, userId, request, response);
    } catch (Throwable error) {
      store.failTask(taskId, readable(error));
      events.publish(
          AgentTaskEvent.of(taskId, AgentEventType.STEP_FAILED, null, readable(error), Map.of()));
    } finally {
      events.complete(taskId);
      cancellations.clear(taskId);
    }
  }

  private void run(
      String taskId,
      Long userId,
      AgentTaskRequest request,
      PerceptionResult perception,
      MetricNormalizationResult metrics,
      ExecutionPlan plan) {
    long runStarted = System.nanoTime();
    long orchestrationMs = 0;
    long answerMs = 0;
    long validationMs = 0;
    try {
      Optional<String> confirmation =
          metricCandidateConfirmations.confirmIfRequested(
              userId, request.memoryId(), request.message());
      if (confirmation.isPresent()) {
        completeConfirmationTask(taskId, userId, request, confirmation.get());
        return;
      }
      long orchestrationStarted = System.nanoTime();
      AgentExecutionResult result =
          orchestrator.execute(
              taskId, plan, userId, request.memoryId(), request.message(), perception, metrics);
      orchestrationMs = elapsedMillis(orchestrationStarted);
      if (result.status() == ExecutionStatus.CANCELLED) return;
      metricCandidateConfirmations.remember(userId, request.memoryId(), result);
      RequestRoute route = perceptionService.route(perception);
      String validated;
      int rejectedClaims;
      if (route == RequestRoute.DANGEROUS) {
        long answerStarted = System.nanoTime();
        validated =
            perception.responseMessage() == null
                ? "该请求存在安全风险，无法为你执行。"
                : perception.responseMessage();
        chatMemoryStore.appendExchange(request.memoryId(), request.message(), validated);
        answerMs = elapsedMillis(answerStarted);
        rejectedClaims = 0;
      } else if (route == RequestRoute.GENERAL_CHAT) {
        events.publish(
            AgentTaskEvent.of(
                taskId,
                AgentEventType.ANSWER_GENERATING,
                null,
                "正在回答常规问题",
                Map.of("route", route.name())));
        long answerStarted = System.nanoTime();
        String chatContext = contexts.contextFor(request.memoryId(), userId);
        validated =
            generalChat
                .chat(
                    request.memoryId(),
                    prompts.generalChatPrompt(
                        LocalDate.now(ZoneId.of("Asia/Shanghai")).toString(), chatContext),
                    request.message())
                .doOnNext(chunk -> publishAnswerChunk(taskId, chunk))
                .collectList()
                .map(parts -> String.join("", parts))
                .block();
        answerMs = elapsedMillis(answerStarted);
        rejectedClaims = 0;
      } else {
        String compactAnswerContext = orchestrator.answerContext(result);
        events.publish(
            AgentTaskEvent.of(
                taskId,
                AgentEventType.ANSWER_GENERATING,
                null,
                "正在根据检索证据组织回答",
                Map.of(
                    "completedSteps", result.completedSteps(),
                    "totalSteps", result.totalSteps(),
                    "answerContextChars", compactAnswerContext.length(),
                    "answerContextEstimatedTokens", estimateTokens(compactAnswerContext))));
        long answerStarted = System.nanoTime();
        if (metricCandidateResponses.hasPendingCandidates(result)) {
          // 不确定候选不得交给最终回答模型自行裁决，直接输出结构化确认请求。
          validated =
              metricCandidateResponses.appendPendingCandidates(
                  "知识图谱未命中，向量库找到了以下不确定候选。候选尚未作为已确认事实使用，请先核对：",
                  result);
          // 该分支不调用 LangChain4j Assistant，因此不会由 ChatMemory 自动持久化。
          // 必须显式保存完整问答，避免用户确认后 MongoDB 只剩确认消息。
          chatMemoryStore.appendExchange(request.memoryId(), request.message(), validated);
          publishAnswerChunk(taskId, validated);
        } else {
          String resolvedPrompt =
              prompts.finalAnswerPrompt(
                  perceptionService.metadata(perception),
                  planningService.metadata(plan),
                  compactAnswerContext,
                  contexts.contextFor(request.memoryId(), userId),
                  preferences.promptContext(userId));
          String answer =
              agent
                  .chat(request.memoryId(), resolvedPrompt, request.message())
                  .doOnNext(chunk -> publishAnswerChunk(taskId, chunk))
                  .collectList()
                  .map(parts -> String.join("", parts))
                  .block();
          // Facts have already passed the ingestion validation gate.
          validated = appendKnowledgeGraphUpdateHint(answer, result);
          if (!java.util.Objects.equals(validated, answer)) {
            publishAnswerChunk(taskId, "\n\n该指标已接入知识图谱。");
          }
        }
        answerMs = elapsedMillis(answerStarted);
        rejectedClaims = 0;
      }
      if (cancellations.isCancelled(taskId)) {
        store.cancel(taskId);
        return;
      }
      store.saveFinalAnswer(taskId, validated);
      int evidenceCount =
          result.observations().values().stream().mapToInt(v -> v.evidence().size()).sum();
      audit.answer(
          taskId,
          evidenceCount,
          rejectedClaims,
          result.status().name(),
          route == RequestRoute.PROFESSIONAL ? prompts.systemPrompt() : route.name());
      contexts.recordTurn(
          request.memoryId(), userId, request.message(), perception, metrics, plan, result);
      profileInference.observeAsync(userId, perception);
      scheduleCompressionAfterAnswer(request.memoryId(), userId);
      try {
        SkillCandidate candidate = skillCandidates.evaluateAndPersist(taskId);
        events.publish(
            AgentTaskEvent.of(
                taskId,
                AgentEventType.SKILL_CANDIDATE_EVALUATED,
                null,
                candidate.recommended()
                    ? "Workflow recommended for Skill extraction"
                    : "Workflow value below Skill threshold",
                Map.of(
                    "recommended",
                    candidate.recommended(),
                    "score",
                    candidate.score(),
                    "workflow",
                    candidate.workflow(),
                    "reasons",
                    candidate.reasons())));
      } catch (Exception candidateError) {
        log.warn(
            "Skill candidate evaluation degraded: taskId={}, reason={}",
            taskId,
            candidateError.getMessage());
      }
      long totalRunMs = elapsedMillis(runStarted);
      events.publish(
          AgentTaskEvent.of(
              taskId,
              AgentEventType.TASK_COMPLETED,
              null,
              "任务已完成：编排 "
                  + orchestrationMs
                  + "ms，回答 "
                  + answerMs
                  + "ms，校验 "
                  + validationMs
                  + "ms，总计 "
                  + totalRunMs
                  + "ms",
              Map.of(
                  "completedSteps",
                  result.completedSteps(),
                  "orchestrationMs",
                  orchestrationMs,
                  "answerMs",
                  answerMs,
                  "validationMs",
                  validationMs,
                  "totalRunMs",
                  totalRunMs)));
      log.info(
          "Agent任务阶段耗时: taskId={}, route={}, orchestrationMs={}, answerMs={}, validationMs={},"
              + " totalRunMs={}",
          taskId,
          route,
          orchestrationMs,
          answerMs,
          validationMs,
          totalRunMs);
    } catch (Throwable error) {
      if (!cancellations.isCancelled(taskId)) {
        store.failTask(taskId, readable(error));
        events.publish(
            AgentTaskEvent.of(taskId, AgentEventType.STEP_FAILED, null, readable(error), Map.of()));
      }
    } finally {
      events.complete(taskId);
      cancellations.clear(taskId);
    }
  }

  public AgentExecutionDetails get(String taskId, Long userId) {
    return queryService.requireOwned(taskId, userId);
  }

  public void cancel(String taskId, Long userId) {
    queryService.requireOwned(taskId, userId);
    cancellations.cancel(taskId);
    store.cancel(taskId);
    events.publish(
        AgentTaskEvent.of(taskId, AgentEventType.TASK_CANCELLED, null, "任务已取消", Map.of()));
  }

  private String readable(Throwable error) {
    Throwable current = error;
    while (current.getCause() != null) current = current.getCause();
    String message = current.getMessage();
    if (message == null || message.isBlank()) return "任务执行失败，请稍后重试";
    String lower = message.toLowerCase(Locale.ROOT);
    if (lower.contains("name for argument")
        || lower.contains("parameter name information")
        || lower.contains("via reflection")
        || lower.contains("stacktrace")
        || lower.contains("nullpointerexception")) {
      return "请求处理失败，请稍后重试";
    }
    if (lower.contains("timeout")) return "知识检索或模型响应超时，请稍后重试";
    if (lower.contains("connection") || lower.contains("unavailable")) return "知识服务暂时不可用，请稍后重试";
    return message.length() > 240 ? "任务执行失败，请稍后重试" : message;
  }

  private int estimateTokens(String value) {
    return value == null || value.isBlank() ? 0 : Math.max(1, (value.length() + 3) / 4);
  }

  private void completeConfirmationTask(
      String taskId, Long userId, AgentTaskRequest request, String response) {
    publishAnswerChunk(taskId, response);
    chatMemoryStore.appendExchange(request.memoryId(), request.message(), response);
    store.finish(taskId, ExecutionStatus.COMPLETED, 0, Map.of(), null);
    store.saveFinalAnswer(taskId, response);
    scheduleCompressionAfterAnswer(request.memoryId(), userId);
    events.publish(
        AgentTaskEvent.of(
            taskId,
            AgentEventType.TASK_COMPLETED,
            null,
            "用户确认指令处理完成",
            Map.of("confirmedMetricCandidate", response.contains("知识图谱已更新"))));
  }

  private void scheduleCompressionAfterAnswer(Long conversationId, Long userId) {
    contextCompression.schedule(conversationId, userId);
  }

  /** 只有检索步骤确认本次确实写入了新指标值时，才向最终回答追加提示。 */
  private String appendKnowledgeGraphUpdateHint(String answer, AgentExecutionResult execution) {
    boolean updated =
        execution.observations().values().stream()
            .anyMatch(result -> Boolean.TRUE.equals(result.data().get("knowledgeGraphUpdated")));
    if (!updated) return answer;
    String value = answer == null ? "" : answer.stripTrailing();
    return value + "\n\n该指标已接入知识图谱。";
  }

  private long elapsedMillis(long startedNanos) {
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
  }

  private void publishAnswerChunk(String taskId, String chunk) {
    if (chunk == null || chunk.isEmpty() || cancellations.isCancelled(taskId)) return;
    events.publish(
        AgentTaskEvent.of(
            taskId, AgentEventType.ANSWER_CHUNK, null, "回答内容生成中", Map.of("chunk", chunk)));
  }
}
