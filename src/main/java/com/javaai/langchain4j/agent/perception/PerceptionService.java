/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.agent.perception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.assistant.PerceptionAssistant;
import com.javaai.langchain4j.prompt.PromptRegistry;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** Runs local safety followed by exactly one context-aware semantic model call. */
/**
 * 用户请求的分层感知入口。
 *
 * <p>高风险请求由本地规则短路；其余请求通过一次统一语义感知同时完成普通/专业路由与专业目标解析。
 */
@Service
public class PerceptionService {
  private final SafetyPerceptionStage safetyStage;
  private final ProfessionalPerceptionStage professionalStage;
  private final ObjectMapper objectMapper;

  @Autowired
  public PerceptionService(
      SafetyPerceptionStage safetyStage,
      ProfessionalPerceptionStage professionalStage,
      ObjectMapper objectMapper) {
    this.safetyStage = safetyStage;
    this.professionalStage = professionalStage;
    this.objectMapper = objectMapper;
  }

  /** Compatibility constructor retained for unit tests and non-Spring embedding. */
  public PerceptionService(
      PerceptionAssistant assistant,
      PerceptionSafetyGuard safetyGuard,
      PromptRegistry promptRegistry,
      ObjectMapper objectMapper) {
    this(
        new SafetyPerceptionStage(safetyGuard),
        new ProfessionalPerceptionStage(
            assistant, promptRegistry, objectMapper, new MetricDictionary(objectMapper)),
        objectMapper);
  }

  public PerceptionResult analyze(String userMessage) {
    return analyze(userMessage, "", "[]");
  }

  public PerceptionResult analyze(String userMessage, String summary, String history) {
    return analyzeFunnel(userMessage, summary, history).result();
  }

  public PerceptionFunnelResult analyzeFunnel(String userMessage, String summary, String history) {
    java.util.ArrayList<PerceptionStageTrace> traces = new java.util.ArrayList<>();

    Optional<PerceptionResult> safety =
        timed("SAFETY", traces, () -> safetyStage.analyze(userMessage));
    if (safety.isPresent()) return result(safety.get(), traces);

    long started = System.nanoTime();
    ResolvedConversationGoal goal = professionalStage.analyzeGoal(userMessage, summary, history);
    PerceptionResult semantic = goal.perception();
    traces.add(
        new PerceptionStageTrace(
            "SEMANTIC", semantic.reason(), elapsedMillis(started), true));
    return result(semantic, traces, goal);
  }

  private Optional<PerceptionResult> timed(
      String stage,
      java.util.List<PerceptionStageTrace> traces,
      java.util.function.Supplier<Optional<PerceptionResult>> action) {
    long started = System.nanoTime();
    Optional<PerceptionResult> result = action.get();
    traces.add(
        new PerceptionStageTrace(
            stage,
            result.map(PerceptionResult::reason).orElse("pass"),
            elapsedMillis(started),
            result.isPresent()));
    return result;
  }

  private long elapsedMillis(long started) {
    return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
  }

  private PerceptionFunnelResult result(
      PerceptionResult result, java.util.List<PerceptionStageTrace> traces) {
    return new PerceptionFunnelResult(result, route(result), traces);
  }

  private PerceptionFunnelResult result(
      PerceptionResult result,
      java.util.List<PerceptionStageTrace> traces,
      ResolvedConversationGoal goal) {
    return new PerceptionFunnelResult(result, route(result), traces, goal);
  }

  public RequestRoute route(PerceptionResult result) {
    if (!result.accepted() || result.riskLevel() == RiskLevel.HIGH) return RequestRoute.DANGEROUS;
    if (result.domain() == DomainType.BANK_ANNUAL_REPORT
        || result.domain() == DomainType.RELATED_FINANCE) return RequestRoute.PROFESSIONAL;
    return RequestRoute.GENERAL_CHAT;
  }

  public String metadata(PerceptionResult result) {
    Map<String, Object> metadata = new LinkedHashMap<>();
    metadata.put("domain", result.domain());
    metadata.put("intent", result.intent());
    metadata.put("banks", result.banks());
    metadata.put("years", result.years());
    metadata.put("metrics", result.metrics());
    metadata.put("outputFormat", result.outputFormat());
    metadata.put("confidence", result.confidence());
    try {
      return objectMapper.writeValueAsString(metadata);
    } catch (Exception exception) {
      throw new IllegalStateException("Cannot serialize perception metadata", exception);
    }
  }
}
