/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.agent.planning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.assistant.PlanningAssistant;
import com.javaai.langchain4j.agent.perception.DomainType;
import com.javaai.langchain4j.agent.perception.IntentType;
import com.javaai.langchain4j.agent.perception.ResolvedConversationGoal;
import com.javaai.langchain4j.agent.perception.SlotResolution;
import com.javaai.langchain4j.knowledge.metric.BankMetricDefinition;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import com.javaai.langchain4j.prompt.PromptRegistry;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 将感知结果和规范化指标转换为可执行的原子任务计划。
 *
 * <p>模型规划失败或返回非法计划时，本服务使用确定性规则生成降级计划，确保请求仍可进入 后续编排流程。
 */
@Service
public class PlanningService {

  private static final Logger log = LoggerFactory.getLogger(PlanningService.class);

  private final PlanningAssistant assistant;
  private final PlanningCapabilityCatalog capabilityCatalog;
  private final PromptRegistry promptRegistry;
  private final ObjectMapper objectMapper;
  private final ExecutionPlanOptimizer optimizer;

  public PlanningService(
      PlanningAssistant assistant,
      PlanningCapabilityCatalog capabilityCatalog,
      PromptRegistry promptRegistry,
      ObjectMapper objectMapper) {
    this.assistant = assistant;
    this.capabilityCatalog = capabilityCatalog;
    this.promptRegistry = promptRegistry;
    this.objectMapper = objectMapper;
    this.optimizer = new ExecutionPlanOptimizer(capabilityCatalog);
  }

  public ExecutionPlan plan(
      ResolvedConversationGoal goal, MetricNormalizationResult metricNormalization) {
    if (goal == null) {
      throw new IllegalArgumentException("规划需要已解析的完整会话目标");
    }
    String userMessage = goal.currentRequest();
    if (goal.domain() == DomainType.OUT_OF_SCOPE
        || goal.domain() == DomainType.GENERAL_CHAT
        || goal.intent() == IntentType.GREETING) {
      return optimizer.optimize(lightweightResponsePlan(goal));
    }
    if (goal.intent() == IntentType.DOCUMENT_SUMMARY) {
      return optimizer.optimize(fallbackPlan(goal, metricNormalization));
    }
    if (isExactMetricLookup(goal, metricNormalization)) {
      return optimizer.optimize(exactMetricLookupPlan(goal, metricNormalization));
    }
    try {
      String context = planningContext(goal, metricNormalization);
      String raw = assistant.plan(graphFirstPlanningPrompt(), context);
      return optimizer.optimize(validate(parse(raw), goal, metricNormalization));
    } catch (Exception exception) {
      log.error("任务规划模型调用或计划校验失败，使用确定性降级计划: message={}", userMessage, exception);
      return optimizer.optimize(fallbackPlan(goal, metricNormalization));
    }
  }

  private String graphFirstPlanningPrompt() {
    return promptRegistry.get("planning.task-planner")
        + """

# Atomic planning contract
Each step represents one independently verifiable capability invocation, not one bank, year,
metric or validation field. When a capability is batchable, combine all compatible targets into
one step. Prefer the fewest capability calls that can satisfy the goal.
A step must use exactly one registered skill, declare only prior-step dependencies,
provide explicit acceptanceCriteria, and never mix retrieval, calculation and writing.
Do not produce ANSWER_GENERATE: final response generation is handled after tool execution.
Pass-through capabilities that only repackage upstream observations should not be planned unless
they materially reduce uncertainty. A simple professional request should normally use no more than
four capability calls; every additional call must produce distinct new information.


# 强制图谱检索规则
知识问答必须直接使用 GRAPH_QUERY 或 SEMANTIC_SEARCH 查询已经写入 Neo4j 的知识图谱。
不得把 DOCUMENT_LOCATE 作为知识检索的前置步骤；只有用户明确要求列出或选择来源文档时才可使用它。
解析中的文档只要已有成功分段写入图谱，就允许基于当前已解析证据回答，并标明覆盖范围可能不完整。
""";
  }

  private ExecutionPlan lightweightResponsePlan(ResolvedConversationGoal goal) {
    AtomicTask answer =
        task(
            "step-1",
            TaskType.ANSWER_GENERATE,
            "直接回应用户，必要时引导其使用银行年报分析能力",
            Map.of("outputFormat", goal.outputFormat().name()),
            List.of(),
            "回答自然、有帮助，不进行无意义的知识库检索");
    return new ExecutionPlan(
        UUID.randomUUID().toString(),
        goal.currentRequest(),
        List.of(answer),
        "LIGHTWEIGHT_ROUTE",
        LocalDateTime.now());
  }

  public String metadata(ExecutionPlan plan) {
    try {
      return objectMapper.writeValueAsString(plan);
    } catch (Exception exception) {
      throw new IllegalStateException("无法生成执行计划元数据", exception);
    }
  }

  private String planningContext(
      ResolvedConversationGoal goal, MetricNormalizationResult metricNormalization)
      throws Exception {
    Map<String, Object> context = new LinkedHashMap<>();
    context.put("schemaVersion", "planning-context/v1");
    context.put("currentRequest", goal.currentRequest());
    context.put("domain", goal.domain());
    context.put("intent", goal.intent());
    context.put("banks", goal.banks());
    context.put("years", goal.years());
    context.put(
        "metrics",
        metricNormalization.normalizedMetrics().stream().map(this::metricContext).toList());
    context.put("unknownMetricTerms", metricNormalization.unknown());
    context.put("comparisonTargets", goal.comparisonTargets());
    context.put("analysisDimensions", goal.analysisDimensions());
    context.put("outputFormat", goal.outputFormat());
    context.put("slotProvenance", slotProvenance(goal.slotResolutions()));
    context.put("supportedTaskTypes", capabilityCatalog.supportedTaskTypes());
    context.put("capabilities", capabilityCatalog.planningCapabilities());
    return objectMapper.writeValueAsString(context);
  }

  private boolean isExactMetricLookup(
      ResolvedConversationGoal goal, MetricNormalizationResult metrics) {
    return goal.intent() == IntentType.METRIC_QUERY
        && goal.banks().size() == 1
        && goal.years().size() == 1
        && metrics.normalizedMetrics().size() == 1
        && metrics.unknown().isEmpty()
        && !metrics.requiresClarification();
  }

  private ExecutionPlan exactMetricLookupPlan(
      ResolvedConversationGoal goal, MetricNormalizationResult metrics) {
    AtomicTask lookup =
        task(
            "step-1",
            TaskType.GRAPH_QUERY,
            "从知识图谱检索已确认的银行年度指标及来源",
            baseInput(goal, metrics),
            List.of(),
            "返回唯一指标值、统一单位及可追溯来源");
    AtomicTask answer =
        task(
            "step-2",
            TaskType.ANSWER_GENERATE,
            "直接呈现指标查询结果和来源",
            Map.of("outputFormat", goal.outputFormat().name()),
            List.of(lookup.id()),
            "忠实呈现检索结果，不扩展未经证据支持的口径说明");
    return new ExecutionPlan(
        UUID.randomUUID().toString(),
        goal.currentRequest(),
        List.of(lookup, answer),
        "DETERMINISTIC_EXACT_METRIC",
        LocalDateTime.now());
  }

  /**
   * 规划器只需要知道最终采用了哪些槽位以及它们来自哪一轮，不需要接触模型证据文本、
   * 对话摘要或原始聊天记录。
   */
  private Map<String, Object> slotProvenance(Map<String, SlotResolution> resolutions) {
    Map<String, Object> result = new LinkedHashMap<>();
    resolutions.forEach(
        (name, resolution) -> {
          if (resolution == null) return;
          result.put(
              name,
              Map.of(
                  "operation", resolution.operation(),
                  "source", resolution.source(),
                  "values", resolution.values()));
        });
    return result;
  }

  private Map<String, Object> metricContext(BankMetricDefinition metric) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("code", metric.code());
    result.put("name", metric.canonicalName());
    result.put("unit", metric.unit());
    result.put("formula", metric.formula());
    result.put("scope", metric.scopeDescription());
    return result;
  }

  private PlanDraft parse(String raw) throws Exception {
    if (raw == null || raw.isBlank()) throw new IllegalArgumentException("规划模型返回为空");
    String json = raw.trim();
    if (json.startsWith("```")) {
      json = json.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
    }
    return objectMapper.readValue(json, PlanDraft.class);
  }

  private ExecutionPlan validate(
      PlanDraft draft,
      ResolvedConversationGoal goal,
      MetricNormalizationResult metricNormalization) {
    if (draft == null || draft.steps() == null || draft.steps().isEmpty()) {
      throw new IllegalArgumentException("执行计划不能为空");
    }
    if (draft.steps().size() > 12) throw new IllegalArgumentException("执行计划超过12步");

    List<AtomicTask> steps = new ArrayList<>();
    Set<String> seenIds = new HashSet<>();
    for (int index = 0; index < draft.steps().size(); index++) {
      StepDraft step = draft.steps().get(index);
      TaskType type = taskType(step.type());
      String id =
          validId(step.id()) && !seenIds.contains(step.id()) ? step.id() : "step-" + (index + 1);
      if (!seenIds.add(id)) throw new IllegalArgumentException("原子步骤ID重复: " + id);
      List<String> dependencies = step.dependencies() == null ? List.of() : step.dependencies();
      if (dependencies.contains(id) || !seenIds.containsAll(dependencies)) {
        throw new IllegalArgumentException("步骤依赖必须引用之前的步骤: " + id);
      }
      Map<String, Object> stepInput =
          enrichKnowledgeQueryInput(step.input(), type, goal, metricNormalization);
      steps.add(
          new AtomicTask(
              id,
              type,
              text(step.description(), type.name()),
              stepInput,
              dependencies,
              skillFor(type, stepInput),
              Math.max(0, Math.min(value(step.maxRetries(), 2), 3)),
              step.required() == null || step.required(),
              text(step.acceptanceCriteria(), "产生可供下一步骤使用的有效结果"),
              TaskStatus.PENDING));
    }

    long answerSteps =
        steps.stream().filter(step -> step.type() == TaskType.ANSWER_GENERATE).count();
    if (answerSteps > 1) throw new IllegalArgumentException("Plan may contain at most one legacy ANSWER_GENERATE task");
    if (steps.stream().noneMatch(step -> step.type() != TaskType.ANSWER_GENERATE)) {
      throw new IllegalArgumentException("Professional plan must contain at least one material capability call");
    }
    return new ExecutionPlan(
        UUID.randomUUID().toString(),
        text(draft.goal(), goal.currentRequest()),
        steps,
        "LLM_VALIDATED",
        LocalDateTime.now());
  }

  /**
   * 为知识检索步骤补齐感知阶段已经确认的银行、年度和指标。
   *
   * <p>规划模型有时只生成检索目标而省略结构化参数；若直接使用该结果，精确指标查缺会被误判为宽泛查询，
   * 从而跳过“向量召回后增量补图”的完整链路。步骤显式提供的参数优先，缺失项才由确定性的感知结果补齐。
   */
  private Map<String, Object> enrichKnowledgeQueryInput(
      Map<String, Object> input,
      TaskType type,
      ResolvedConversationGoal goal,
      MetricNormalizationResult metrics) {
    Map<String, Object> result =
        new LinkedHashMap<>(input == null ? Map.of() : input);
    if (type != TaskType.GRAPH_QUERY && type != TaskType.SEMANTIC_SEARCH) return result;
    baseInput(goal, metrics)
        .forEach(
            (key, value) -> {
              Object current = result.get(key);
              if (current == null || (current instanceof java.util.Collection<?> items && items.isEmpty())) {
                result.put(key, value);
              }
            });
    return result;
  }

  private ExecutionPlan fallbackPlan(
      ResolvedConversationGoal goal, MetricNormalizationResult metrics) {
    List<AtomicTask> steps = new ArrayList<>();
    Map<String, Object> baseInput = baseInput(goal, metrics);
    TaskType retrievalType =
        goal.intent() == IntentType.RISK_ANALYSIS
                || goal.intent() == IntentType.BUSINESS_ANALYSIS
                || goal.intent() == IntentType.DOCUMENT_SUMMARY
            ? TaskType.SEMANTIC_SEARCH
            : TaskType.GRAPH_QUERY;
    steps.add(
        task(
            "step-1",
            retrievalType,
            "直接从已解析知识图谱检索相关年报证据",
            baseInput,
            List.of(),
            "获得带来源的图谱数据或文本证据"));

    String previous = "step-1";
    if (!metrics.normalizedMetrics().isEmpty()
        || goal.intent() == IntentType.METRIC_QUERY
        || goal.intent() == IntentType.METRIC_COMPARISON
        || goal.intent() == IntentType.TREND_ANALYSIS) {
      String metricStepId = "step-" + (steps.size() + 1);
      steps.add(
          task(
              metricStepId,
              TaskType.METRIC_VALIDATE,
              "校验指标口径、单位和报告期",
              baseInput,
              List.of(previous),
              "指标具有一致口径和有效来源"));
      previous = metricStepId;
    }
    if (goal.intent() == IntentType.METRIC_COMPARISON
        || goal.intent() == IntentType.TREND_ANALYSIS) {
      String compareStepId = "step-" + (steps.size() + 1);
      steps.add(
          task(
              compareStepId,
              TaskType.BANK_COMPARE,
              "按同一口径比较指标",
              baseInput,
              List.of(previous),
              "形成可比差异及不可比项说明"));
      previous = compareStepId;
    }
    String answerId = "step-" + (steps.size() + 1);
    steps.add(
        task(
            answerId,
            TaskType.ANSWER_GENERATE,
            "生成带来源的最终回答",
            Map.of("outputFormat", goal.outputFormat().name()),
            List.of(previous),
            "回答覆盖用户目标并区分事实、计算和分析判断"));
    return new ExecutionPlan(
        UUID.randomUUID().toString(),
        goal.currentRequest(),
        steps,
        "DETERMINISTIC_FALLBACK",
        LocalDateTime.now());
  }

  private Map<String, Object> baseInput(
      ResolvedConversationGoal goal, MetricNormalizationResult metrics) {
    Map<String, Object> input = new LinkedHashMap<>();
    input.put("banks", goal.banks());
    input.put("years", goal.years());
    input.put(
        "metricCodes",
        metrics.normalizedMetrics().stream().map(BankMetricDefinition::code).toList());
    input.put(
        "metricNames",
        metrics.normalizedMetrics().stream().map(BankMetricDefinition::canonicalName).toList());
    input.put("unknownMetricTerms", metrics.unknown());
    input.put("comparisonTargets", goal.comparisonTargets());
    input.put("analysisDimensions", goal.analysisDimensions());
    return input;
  }

  private AtomicTask task(
      String id,
      TaskType type,
      String description,
      Map<String, Object> input,
      List<String> dependencies,
      String acceptanceCriteria) {
    return new AtomicTask(
        id,
        type,
        description,
        input,
        dependencies,
        skillFor(type, input),
        2,
        true,
        acceptanceCriteria,
        TaskStatus.PENDING);
  }

  private TaskType taskType(String value) {
    if (value == null) throw new IllegalArgumentException("原子步骤缺少类型");
    try {
      TaskType type = TaskType.valueOf(value.trim().toUpperCase(Locale.ROOT));
      if (!capabilityCatalog.supportedTaskTypes().contains(type)) {
        throw new IllegalArgumentException("不支持的原子任务类型: " + value);
      }
      return type;
    } catch (IllegalArgumentException exception) {
      throw new IllegalArgumentException("不支持的原子任务类型: " + value, exception);
    }
  }

  private boolean validId(String value) {
    return value != null && value.matches("[a-zA-Z][a-zA-Z0-9_-]{0,39}");
  }

  private int value(Integer value, int fallback) {
    return value == null ? fallback : value;
  }

  /** Exact metric retrieval always uses the same deterministic skill as the A+B hard route. */
  private String skillFor(TaskType type, Map<String, Object> input) {
    if (type == TaskType.GRAPH_QUERY && exactMetricInput(input)) {
      return "knowledge.metric.lookup";
    }
    return capabilityCatalog.skillFor(type);
  }

  private boolean exactMetricInput(Map<String, Object> input) {
    if (input == null) return false;
    return populated(input.get("banks"))
        && populated(input.get("years"))
        && (populated(input.get("metricCodes")) || populated(input.get("metricNames")));
  }

  private boolean populated(Object value) {
    if (value instanceof java.util.Collection<?> values) return !values.isEmpty();
    return value != null && !String.valueOf(value).isBlank();
  }

  private String text(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value.trim();
  }

  private record PlanDraft(String goal, List<StepDraft> steps) {}

  private record StepDraft(
      String id,
      String type,
      String description,
      Map<String, Object> input,
      List<String> dependencies,
      Integer maxRetries,
      Boolean required,
      String acceptanceCriteria) {}
}
