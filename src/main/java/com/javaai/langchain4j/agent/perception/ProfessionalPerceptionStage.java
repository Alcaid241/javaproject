/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.perception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.assistant.PerceptionAssistant;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.prompt.PromptRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ProfessionalPerceptionStage {
  private static final Logger log = LoggerFactory.getLogger(ProfessionalPerceptionStage.class);
  private final PerceptionAssistant assistant;
  private final PromptRegistry prompts;
  private final ObjectMapper objectMapper;
  private final MetricDictionary metricDictionary;

  public ProfessionalPerceptionStage(
      PerceptionAssistant assistant,
      PromptRegistry prompts,
      ObjectMapper objectMapper,
      MetricDictionary metricDictionary) {
    this.assistant = assistant;
    this.prompts = prompts;
    this.objectMapper = objectMapper;
    this.metricDictionary = metricDictionary;
  }

  public PerceptionResult analyze(String message, String summary, String history) {
    return analyzeGoal(message, summary, history).perception();
  }

  public ResolvedConversationGoal analyzeGoal(String message, String summary, String history) {
    try {
      String raw = assistant.analyze(prompt(), input(message, summary, history));
      Draft draft = parse(raw);
      PerceptionResult perception = normalize(draft, message, history);
      return goal(draft, message, summary, history, perception);
    } catch (Exception error) {
      log.error("专业感知模型调用或结构化解析失败，使用本地降级分类: message={}", message, error);
      PerceptionResult perception = fallback(message);
      return fallbackGoal(message, perception);
    }
  }

  private String prompt() {
    return prompts.get("perception.intent-classifier")
        + """

	你是安全规则之后唯一的语义感知阶段。输入包含历史摘要、最近十轮原始消息和本轮输入。
	一次完成GENERAL_CHAT、专业领域和OUT_OF_SCOPE判定；专业请求还必须识别银行、年份、指标、输出格式、缺失参数与置信度。
	领域首先根据用户最新一条消息的真实意图判断；上下文只用于解析省略、指代、纠正和延续关系。
	普通聊天使用GENERAL_CHAT，不得为了填充专业字段而继承无关的历史银行或指标。
对省略表达应基于给定上下文解析；证据不足时列入missingFields，不得猜测。
槽位继承必须逐项处理：本轮明确出现的银行、年份或指标覆盖该槽位的历史值，
		只有本轮省略的槽位才允许从上下文继承。不得把已被本轮替换的历史银行继续加入banks。
		“某银行的也查下/也看下”表示对本轮明确的新银行重复上一轮查询：银行REPLACE，年份和指标INHERIT；
		除非用户明确要求比较、对比或差异分析，否则不得将“也”解释为APPEND或METRIC_COMPARISON。
	同时输出comparisonTargets、analysisDimensions、ambiguities和slotResolutions。
	slotResolutions必须分别说明banks、years、metrics、intent的operation、source和evidence。
	operation只能是SET、REPLACE、INHERIT、APPEND、CLEAR、UNRESOLVED；
		source只能是CURRENT_MESSAGE、RECENT_TURN、WORKING_CONTEXT、DICTIONARY_NORMALIZATION、MODEL_INFERENCE、NONE。
	如果输入中存在“待澄清目标”，本轮消息应优先用于补全其中缺失或有歧义的槽位；
	本轮明确更换话题时不得强行继承待澄清目标。
		""";
  }

  private String input(String message, String summary, String history) {
    return "【Redis工作上下文】\n%s\n【近期原始消息】\n%s\n【本轮输入】\n%s"
        .formatted(blank(summary, "无"), blank(history, "[]"), blank(message, ""));
  }

  private Draft parse(String raw) throws Exception {
    if (raw == null || raw.isBlank()) throw new IllegalArgumentException("专业感知模型返回为空");
    String json = raw.trim();
    if (json.startsWith("```"))
      json = json.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
    return objectMapper.readValue(json, Draft.class);
  }

  private PerceptionResult normalize(Draft draft, String currentMessage, String history) {
    DomainType domain = enumValue(DomainType.class, draft.domain(), DomainType.UNCERTAIN);
    IntentType intent = enumValue(IntentType.class, draft.intent(), IntentType.OTHER);
    OutputFormat format = enumValue(OutputFormat.class, draft.outputFormat(), OutputFormat.DEFAULT);
    RiskLevel risk = enumValue(RiskLevel.class, draft.riskLevel(), RiskLevel.NORMAL);
    if (risk == RiskLevel.HIGH)
      return new PerceptionResult(
          false,
          false,
          DomainType.OUT_OF_SCOPE,
          IntentType.OTHER,
          List.of(),
          List.of(),
          List.of(),
          OutputFormat.DEFAULT,
          RiskLevel.HIGH,
          List.of(),
          1,
          text(draft.reason()),
          "This request cannot be processed under the system safety policy.");
    List<String> banks = applyCurrentMessageReplacement(
        "banks", clean(draft.banks()), draft.slotResolutions(), currentMessage);
    if (intent == IntentType.METRIC_COMPARISON && banks.size() < 2) {
      intent = IntentType.METRIC_QUERY;
    }
    return new PerceptionResult(
        true,
        !clean(draft.missingFields()).isEmpty(),
        domain,
        intent,
        banks,
        years(draft.years()),
        clean(draft.metrics()),
        format,
        risk,
        clean(draft.missingFields()),
        clamp(draft.confidence()),
        text(draft.reason()),
        null);
  }

  private List<String> applyCurrentMessageReplacement(
      String slot,
      List<String> values,
      Map<String, SlotDraft> declared,
      String currentMessage) {
    SlotDraft resolution = declared == null ? null : declared.get(slot);
    if (resolution == null
        || enumValue(SlotOperation.class, resolution.operation(), SlotOperation.UNRESOLVED)
            != SlotOperation.REPLACE
        || enumValue(SlotSource.class, resolution.source(), SlotSource.NONE)
            != SlotSource.CURRENT_MESSAGE
        || currentMessage == null) {
      return values;
    }
    List<String> explicit = values.stream().filter(currentMessage::contains).toList();
    return explicit.isEmpty() ? values : explicit;
  }

  private ResolvedConversationGoal goal(
      Draft draft,
      String message,
      String summary,
      String history,
      PerceptionResult perception) {
    Map<String, SlotResolution> slots = new LinkedHashMap<>();
    slots.put(
        "banks",
        resolution(
            "banks", draft.slotResolutions(), perception.banks(), message, summary, history));
    slots.put(
        "years",
        resolution(
            "years",
            draft.slotResolutions(),
            perception.years().stream().map(String::valueOf).toList(),
            message,
            summary,
            history));
    slots.put(
        "metrics",
        resolution(
            "metrics", draft.slotResolutions(), perception.metrics(), message, summary, history));
    slots.put(
        "intent",
        resolution(
            "intent",
            draft.slotResolutions(),
            List.of(perception.intent().name()),
            message,
            summary,
            history));
    List<String> missing = clean(draft.missingFields());
    List<String> ambiguities = clean(draft.ambiguities());
    GoalResolutionStatus status =
        missing.isEmpty() && ambiguities.isEmpty()
            ? GoalResolutionStatus.RESOLVED
            : GoalResolutionStatus.NEEDS_CLARIFICATION;
    List<String> comparisonTargets =
        perception.intent() == IntentType.METRIC_COMPARISON
            ? clean(draft.comparisonTargets()).stream()
                .filter(perception.banks()::contains)
                .toList()
            : List.of();
    return new ResolvedConversationGoal(
        message,
        perception.domain(),
        perception.intent(),
        perception.banks(),
        perception.years(),
        perception.metrics(),
        comparisonTargets,
        clean(draft.analysisDimensions()),
        perception.outputFormat(),
        status,
        ambiguities,
        missing,
        perception.confidence(),
        slots,
        perception);
  }

  private SlotResolution resolution(
      String name,
      Map<String, SlotDraft> declared,
      List<String> values,
      String message,
      String summary,
      String history) {
    SlotDraft draft = declared == null ? null : declared.get(name);
    if (draft != null) {
      return new SlotResolution(
          enumValue(SlotOperation.class, draft.operation(), SlotOperation.UNRESOLVED),
          enumValue(SlotSource.class, draft.source(), SlotSource.NONE),
          values,
          text(draft.evidence()));
    }
    if (values.isEmpty()) {
      return new SlotResolution(SlotOperation.UNRESOLVED, SlotSource.NONE, values, "");
    }
    boolean explicit =
        values.stream().anyMatch(value -> value != null && message != null && message.contains(value));
    if ("years".equals(name) && message != null) {
      explicit = values.stream().anyMatch(message::contains);
    }
    if (explicit) {
      return new SlotResolution(
          SlotOperation.REPLACE, SlotSource.CURRENT_MESSAGE, values, "本轮明确表达");
    }
    if ((history != null && !history.isBlank()) || (summary != null && !summary.isBlank())) {
      return new SlotResolution(
          SlotOperation.INHERIT, SlotSource.RECENT_TURN, values, "根据最近相关上下文继承");
    }
    return new SlotResolution(
        SlotOperation.SET, SlotSource.MODEL_INFERENCE, values, "由本轮语义解析得到");
  }

  private ResolvedConversationGoal fallbackGoal(String message, PerceptionResult perception) {
    return new ResolvedConversationGoal(
        message,
        perception.domain(),
        perception.intent(),
        perception.banks(),
        perception.years(),
        perception.metrics(),
        List.of(),
        List.of(),
        perception.outputFormat(),
        perception.missingFields().isEmpty()
            ? GoalResolutionStatus.RESOLVED
            : GoalResolutionStatus.NEEDS_CLARIFICATION,
        List.of(),
        perception.missingFields(),
        perception.confidence(),
        Map.of(),
        perception);
  }

  private PerceptionResult fallback(String message) {
    String value = message == null ? "" : message.toLowerCase(Locale.ROOT);
    boolean professional =
        List.of(
                "银行", "年报", "财报", "不良率", "拨备", "净息差", "资本充足率", "贷款", "存款", "营收", "净利润", "roe",
                "roa")
            .stream()
            .anyMatch(value::contains);
    return new PerceptionResult(
        true,
        false,
        professional ? DomainType.RELATED_FINANCE : DomainType.GENERAL_CHAT,
        IntentType.OTHER,
        List.of(),
        List.of(),
        List.of(),
        OutputFormat.DEFAULT,
        RiskLevel.NORMAL,
        List.of(),
        professional ? 0.5 : 0.2,
        professional ? "模型不可用，本地规则判定为银行相关" : "模型不可用，降级为常规聊天",
        null);
  }

  private <E extends Enum<E>> E enumValue(Class<E> type, String value, E fallback) {
    try {
      return value == null ? fallback : Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ignored) {
      return fallback;
    }
  }

  private List<String> clean(List<String> values) {
    return values == null
        ? List.of()
        : values.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(v -> !v.isBlank())
            .distinct()
            .toList();
  }

  private List<Integer> years(List<Integer> values) {
    return values == null
        ? List.of()
        : values.stream()
            .filter(Objects::nonNull)
            .filter(v -> v >= 1900 && v <= 2100)
            .distinct()
            .toList();
  }

  private double clamp(Double value) {
    return value == null || value.isNaN() ? 0 : Math.max(0, Math.min(value, 1));
  }

  private String text(String value) {
    return value == null ? "" : value.trim();
  }

  private String blank(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value;
  }

  private record Draft(
      String domain,
      String intent,
      List<String> banks,
      List<Integer> years,
      List<String> metrics,
      String outputFormat,
      String riskLevel,
      List<String> missingFields,
      Double confidence,
      String reason,
      List<String> comparisonTargets,
      List<String> analysisDimensions,
      List<String> ambiguities,
      Map<String, SlotDraft> slotResolutions) {}

  private record SlotDraft(String operation, String source, String evidence) {}
}
