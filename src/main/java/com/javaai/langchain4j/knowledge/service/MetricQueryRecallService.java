/** 文件职责：在图谱缺少指标值时，从高置信度向量片段抽取指标供当前查询使用。 */
package com.javaai.langchain4j.knowledge.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.assistant.MetricValueRecallExtractor;
import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import com.javaai.langchain4j.knowledge.evidence.EvidenceSource;
import com.javaai.langchain4j.knowledge.evidence.KnowledgeEvidence;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import com.javaai.langchain4j.knowledge.model.RecalledMetricValue;
import com.javaai.langchain4j.knowledge.model.VectorRecallMatch;
import com.javaai.langchain4j.knowledge.repository.BankMetricSeriesRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class MetricQueryRecallService {
  private static final Logger log = LoggerFactory.getLogger(MetricQueryRecallService.class);
  private static final int MAX_VECTOR_RESULTS = 10;
  private static final double MIN_VECTOR_SCORE = 0.8;
  private static final Pattern VALUE_WITH_UNIT =
      Pattern.compile("([-+]?\\d[\\d,]*(?:\\.\\d+)?)\\s*(亿元|百万元|万元|千元|元|%|％|元/股|元／股)");
  private static final Pattern DECLARED_UNIT =
      Pattern.compile("(?:单位|金额单位)\\s*[:：]?\\s*(?:人民币)?\\s*(亿元|百万元|万元|千元|元|%|％|元/股|元／股)");

  private final BankMetricSeriesRepository metricRepository;
  private final KnowledgeVectorRetriever vectorRetriever;
  private final MetricValueRecallExtractor extractor;
  private final ObjectMapper json;
  private final MetricGraphCompletionService graphCompletionService;

  @Autowired
  public MetricQueryRecallService(
      BankMetricSeriesRepository metricRepository,
      KnowledgeVectorRetriever vectorRetriever,
      MetricValueRecallExtractor extractor,
      ObjectMapper json,
      MetricGraphCompletionService graphCompletionService) {
    this.metricRepository = metricRepository;
    this.vectorRetriever = vectorRetriever;
    this.extractor = extractor;
    this.json = json;
    this.graphCompletionService = graphCompletionService;
  }

  /** 保留不执行图谱写入的构造方式，供隔离抽取逻辑的单元测试使用。 */
  public MetricQueryRecallService(
      BankMetricSeriesRepository metricRepository,
      KnowledgeVectorRetriever vectorRetriever,
      MetricValueRecallExtractor extractor,
      ObjectMapper json) {
    this(metricRepository, vectorRetriever, extractor, json, null);
  }

  public RecallOutcome recallWhenMissing(Long userId, MetricQuery query) {
    if (query == null || !query.isExact()) {
      log.debug("跳过指标增量补全：查询缺少银行、年度或指标编码，query={}", query);
      return RecallOutcome.notHandled();
    }
    boolean graphFailed = false;
    try {
      List<BankMetricPoint> graphValues =
          metricRepository.find(userId, query.banks(), query.years(), query.metricCodes());
      if (!graphValues.isEmpty()) {
        return new RecallOutcome(
            true, graphValues.stream().map(this::graphEvidence).toList(), false, false);
      }
    } catch (RuntimeException exception) {
      graphFailed = true;
      log.warn("查询图谱指标失败，继续尝试向量召回：query={}", query, exception);
    }

    return recallFromVectorAfterGraphMiss(userId, query, graphFailed);
  }

  /** Vector Top-K branch used only after the dedicated Neo4j lookup tool returned no rows. */
  public RecallOutcome recallFromVectorAfterGraphMiss(Long userId, MetricQuery query) {
    if (query == null || !query.isExact()) return RecallOutcome.notHandled();
    return recallFromVectorAfterGraphMiss(userId, query, false);
  }

  private RecallOutcome recallFromVectorAfterGraphMiss(
      Long userId, MetricQuery query, boolean graphFailed) {
    try {
      List<VectorRecallMatch> matches =
          vectorRetriever.search(query.retrievalText(), MAX_VECTOR_RESULTS, MIN_VECTOR_SCORE);
      if (matches.isEmpty()) {
        log.info("指标增量补全未命中分数不低于 {} 的向量：query={}", MIN_VECTOR_SCORE, query);
        return new RecallOutcome(true, List.of(), graphFailed, false);
      }
      List<RecallCandidate> candidates = reconcileCandidates(extract(query, matches));
      if (candidates.isEmpty()) {
        log.info("向量命中但未抽取到与目标银行、年度和指标一致的数值：query={}", query);
        // 精确指标查询不能把相似但不包含目标指标的原始片段交给回答模型，
        // 否则模型可能把其他指标误写成目标指标，或误称为图谱命中。
        return new RecallOutcome(true, List.of(), graphFailed, false);
      }
      List<RecalledMetricValue> confirmedValues = autoWritableValues(candidates);
      boolean graphCompleted = false;
      if (!confirmedValues.isEmpty() && graphCompletionService != null) {
        try {
          MetricGraphCompletionService.CompletionResult completion =
              graphCompletionService.complete(userId, confirmedValues);
          graphCompleted = completion.written() > 0;
        } catch (RuntimeException exception) {
          graphFailed = true;
          log.warn("指标向量召回成功但写入知识图谱失败：query={}", query, exception);
        }
      }
      boolean completionStatus = graphCompleted;
      List<KnowledgeEvidence> evidence =
          candidates.stream().map(candidate -> evidence(candidate, completionStatus)).toList();
      return new RecallOutcome(true, evidence, graphFailed, false);
    } catch (RuntimeException exception) {
      log.warn("指标向量召回失败：query={}", query, exception);
      return new RecallOutcome(true, List.of(), graphFailed, true);
    }
  }

  private List<RecallCandidate> extract(MetricQuery query, List<VectorRecallMatch> matches) {
    try {
      String input = json.writeValueAsString(Map.of("query", query, "matches", matches));
      String response = cleanJson(extractor.extract(input));
      List<ExtractionItem> items = json.readValue(response, new TypeReference<>() {});
      Map<String, VectorRecallMatch> byId = new LinkedHashMap<>();
      matches.forEach(match -> byId.put(match.id(), match));
      List<RecallCandidate> result = new ArrayList<>();
      for (ExtractionItem item : items) {
        VectorRecallMatch match = byId.get(item.vectorId());
        if (match == null
            || match.score() < MIN_VECTOR_SCORE
            || !complete(item)
            || !matchesQuery(query, item)) continue;
        boolean uncertain =
            Boolean.TRUE.equals(item.uncertain()) || match.text().contains("校验状态: CONFLICT");
        String resolvedUnit = resolveUnit(item.rawValue(), item.unit(), item.evidence(), match.text());
        BigDecimal resolvedNumber = resolveNumber(item.rawValue(), item.numericValue());
        if (resolvedNumber == null) continue;
        RecalledMetricValue value =
            new RecalledMetricValue(
                item.vectorId(),
                item.bankName(),
                item.reportYear(),
                item.metricCode(),
                item.metricName(),
                resolvedNumber.stripTrailingZeros().toPlainString(),
                resolvedNumber.doubleValue(),
                resolvedUnit,
                safe(item.scope()),
                item.evidence(),
                match.source(),
                match.documentName(),
                match.score());
        result.add(new RecallCandidate(value, uncertain, uncertaintyReason(item, match, uncertain)));
      }
      return List.copyOf(result);
    } catch (Exception exception) {
      log.warn("指标向量证据抽取或解析失败：query={}", query, exception);
      return List.of();
    }
  }

  /**
   * 同一银行、年度和指标可能被多个向量片段召回。只有所有候选的标准化数值和单位一致时，
   * 才允许绕过人工确认；写入时选置信度最高的一条，避免为重复证据创建多个事实节点。
   */
  private List<RecallCandidate> reconcileCandidates(List<RecallCandidate> candidates) {
    Map<String, List<RecallCandidate>> groups = new LinkedHashMap<>();
    for (RecallCandidate candidate : candidates) {
      groups.computeIfAbsent(candidateKey(candidate.value()), ignored -> new ArrayList<>()).add(candidate);
    }
    List<RecallCandidate> result = new ArrayList<>();
    for (List<RecallCandidate> group : groups.values()) {
      List<RecallCandidate> comparable =
          group.stream().filter(candidate -> canonicalValue(candidate.value()).isPresent()).toList();
      boolean consistent = consistentValueAndUnit(comparable);
      if (consistent) {
        RecallCandidate best =
            comparable.stream()
                .max(java.util.Comparator.comparingDouble(candidate -> candidate.value().vectorScore()))
                .orElseThrow();
        result.add(new RecallCandidate(best.value(), false, ""));
        continue;
      }
      List<RecallCandidate> candidatesToKeep = deduplicateUncertain(group);
      for (RecallCandidate candidate : candidatesToKeep) {
        String reason =
            candidate.uncertain() && !safe(candidate.reason()).isBlank()
                ? candidate.reason()
                : "同一指标的向量候选数值或单位不一致";
        result.add(new RecallCandidate(candidate.value(), true, reason));
      }
    }
    return List.copyOf(result);
  }

  private List<RecalledMetricValue> autoWritableValues(List<RecallCandidate> candidates) {
    Map<String, RecallCandidate> selected = new LinkedHashMap<>();
    candidates.stream()
        .filter(candidate -> !candidate.uncertain())
        .forEach(
            candidate ->
                selected.merge(
                    candidateKey(candidate.value()),
                    candidate,
                    (left, right) ->
                        left.value().vectorScore() >= right.value().vectorScore() ? left : right));
    return selected.values().stream().map(RecallCandidate::value).toList();
  }

  private boolean consistentValueAndUnit(List<RecallCandidate> group) {
    if (group.isEmpty()) return false;
    // 单条证据无法用交叉一致性消除其自身的不确定性。
    if (group.size() == 1 && group.get(0).uncertain()) return false;
    CanonicalValue first = canonicalValue(group.get(0).value()).orElseThrow();
    return group.stream()
        .map(RecallCandidate::value)
        .map(this::canonicalValue)
        .allMatch(value -> value.isPresent() && first.equals(value.get()));
  }

  private String resolveUnit(String rawValue, String suppliedUnit, String evidence, String vectorText) {
    Matcher raw = VALUE_WITH_UNIT.matcher(safe(rawValue));
    if (raw.find()) return normalizeUnit(raw.group(2));
    String supplied = normalizeUnit(suppliedUnit);
    if (!supplied.isBlank()) return supplied;
    Matcher declared = DECLARED_UNIT.matcher(safe(evidence) + "\n" + safe(vectorText));
    return declared.find() ? normalizeUnit(declared.group(1)) : "";
  }

  /** 将模型可能返回的“405.82亿元”等混合字段拆成纯数值，单位由 resolveUnit 单独维护。 */
  private BigDecimal resolveNumber(String rawValue, Double suppliedNumber) {
    Matcher raw = VALUE_WITH_UNIT.matcher(safe(rawValue));
    if (raw.find()) return decimal(raw.group(1));
    BigDecimal plain = decimal(rawValue);
    return plain != null ? plain : suppliedNumber == null ? null : BigDecimal.valueOf(suppliedNumber);
  }

  /** 冲突候选按业务事实去重；相同规范值、口径和来源只保留召回分最高的一条。 */
  private List<RecallCandidate> deduplicateUncertain(List<RecallCandidate> candidates) {
    Map<String, RecallCandidate> unique = new LinkedHashMap<>();
    for (RecallCandidate candidate : candidates) {
      RecalledMetricValue value = candidate.value();
      String canonical =
          canonicalValue(value)
              .map(item -> item.value().toPlainString() + "|" + item.unit())
              .orElse(normalizeText(value.rawValue()) + "|" + normalizeUnit(value.unit()));
      String key =
          candidateKey(value)
              + "|"
              + canonical
              + "|"
              + normalizeText(value.scope())
              + "|"
              + normalizeText(value.documentName());
      unique.merge(
          key,
          candidate,
          (left, right) ->
              left.value().vectorScore() >= right.value().vectorScore() ? left : right);
    }
    return List.copyOf(unique.values());
  }

  private Optional<CanonicalValue> canonicalValue(RecalledMetricValue value) {
    if (value == null) return Optional.empty();
    String unit = normalizeUnit(value.unit());
    BigDecimal number = null;
    Matcher raw = VALUE_WITH_UNIT.matcher(safe(value.rawValue()));
    if (raw.find()) {
      number = decimal(raw.group(1));
      unit = normalizeUnit(raw.group(2));
    } else if (value.numericValue() != null) {
      number = BigDecimal.valueOf(value.numericValue());
    }
    if (number == null || unit.isBlank()) return Optional.empty();
    return Optional.of(
        new CanonicalValue(number.multiply(multiplier(unit)).stripTrailingZeros(), baseUnit(unit)));
  }

  private BigDecimal decimal(String value) {
    try {
      return new BigDecimal(safe(value).replace(",", "").trim());
    } catch (RuntimeException ignored) {
      return null;
    }
  }

  private BigDecimal multiplier(String unit) {
    return switch (normalizeUnit(unit)) {
      case "亿元" -> new BigDecimal("100000000");
      case "百万元" -> new BigDecimal("1000000");
      case "万元" -> new BigDecimal("10000");
      case "千元" -> new BigDecimal("1000");
      default -> BigDecimal.ONE;
    };
  }

  private String baseUnit(String unit) {
    return switch (normalizeUnit(unit)) {
      case "亿元", "百万元", "万元", "千元", "元" -> "元";
      default -> normalizeUnit(unit);
    };
  }

  private String normalizeUnit(String unit) {
    return safe(unit).trim().replace('％', '%').replace("／", "/");
  }

  private String candidateKey(RecalledMetricValue value) {
    String metric = safe(value.metricCode()).isBlank() ? value.metricName() : value.metricCode();
    return normalizeBank(value.bankName())
        + "|"
        + value.reportYear()
        + "|"
        + normalizeText(metric);
  }

  private String uncertaintyReason(
      ExtractionItem item, VectorRecallMatch match, boolean uncertain) {
    if (!uncertain) return "";
    String modelReason = safe(item.uncertaintyReason()).trim();
    if (!modelReason.isBlank()) return modelReason;
    String marker = "不确定原因:";
    int start = safe(match.text()).indexOf(marker);
    if (start >= 0) {
      String remainder = match.text().substring(start + marker.length()).strip();
      int end = remainder.indexOf('\n');
      String storedReason = (end >= 0 ? remainder.substring(0, end) : remainder).trim();
      if (!storedReason.isBlank() && !"无".equals(storedReason)) return storedReason;
    }
    return "该片段在解析校验中被标记为 CONFLICT，数值、单位或统计口径无法唯一确认";
  }

  private boolean complete(ExtractionItem item) {
    return item != null
        && !safe(item.vectorId()).isBlank()
        && !safe(item.bankName()).isBlank()
        && item.reportYear() != null
        && !safe(item.metricName()).isBlank()
        && !safe(item.rawValue()).isBlank()
        && item.numericValue() != null
        && !safe(item.evidence()).isBlank();
  }

  /** 防止抽取模型从同一片段中的其他银行、年度或指标生成错误的补全记录。 */
  private boolean matchesQuery(MetricQuery query, ExtractionItem item) {
    if (!query.years().contains(item.reportYear())) return false;
    boolean bankMatches =
        query.banks().stream()
            .map(this::normalizeBank)
            .anyMatch(bank -> bank.equals(normalizeBank(item.bankName())));
    if (!bankMatches) return false;
    String metricCode = safe(item.metricCode()).trim();
    if (!metricCode.isBlank()) {
      return query.metricCodes().stream().anyMatch(code -> code.equalsIgnoreCase(metricCode));
    }
    String metricName = normalizeText(item.metricName());
    return query.metricNames().stream()
        .map(this::normalizeText)
        .anyMatch(metricName::equals);
  }

  private String normalizeBank(String value) {
    return normalizeText(value).replace("股份有限公司", "").replace("有限公司", "");
  }

  private String normalizeText(String value) {
    return safe(value).replaceAll("[\\s_\\-—（）()]", "").toLowerCase(java.util.Locale.ROOT);
  }

  private KnowledgeEvidence evidence(RecallCandidate candidate, boolean graphCompleted) {
    RecalledMetricValue value = candidate.value();
    Map<String, Object> metadata = new LinkedHashMap<>();
    metadata.put("source", value.source());
    metadata.put("document_name", value.documentName());
    metadata.put("bank", value.bankName());
    metadata.put("year", value.reportYear());
    metadata.put("metric_code", safe(value.metricCode()));
    metadata.put("metric_name", value.metricName());
    metadata.put("raw_value", value.rawValue());
    metadata.put("numeric_value", value.numericValue());
    metadata.put("unit", value.unit());
    metadata.put("scope", value.scope());
    metadata.put("vector_score", value.vectorScore());
    metadata.put("evidence", value.evidence());
    metadata.put("vector_id", value.vectorId());
    metadata.put("candidate_status", candidate.uncertain() ? "UNCERTAIN" : "CONFIRMED");
    metadata.put("uncertainty_reason", candidate.reason());
    metadata.put("requires_user_confirmation", candidate.uncertain());
    metadata.put(
        "graph_completion",
        !candidate.uncertain() && graphCompleted ? "COMPLETED" : "NOT_WRITTEN");
    String text =
        "银行："
            + value.bankName()
            + "\n报告年度："
            + value.reportYear()
            + "\n指标："
            + value.metricName()
            + "\n数值："
            + value.rawValue()
            + "\n单位："
            + value.unit()
            + "\n召回置信度："
            + String.format(java.util.Locale.ROOT, "%.4f", value.vectorScore())
            + (candidate.uncertain()
                ? "\n候选状态：不确定，不会自动加入知识图谱"
                    + "\n不确定原因："
                    + candidate.reason()
                    + "\n处理建议：请用户自行判断是否确认加入知识图谱"
                : "\n候选状态：已确认")
            + "\n证据来源："
            + value.source()
            + "\n原文证据："
            + value.evidence();
    return new KnowledgeEvidence(
        value.vectorId(),
        EvidenceSource.VECTOR,
        value.documentName(),
        text,
        value.vectorScore(),
        metadata);
  }

  private KnowledgeEvidence graphEvidence(BankMetricPoint point) {
    Map<String, Object> metadata = new LinkedHashMap<>();
    metadata.put("bank", point.bank());
    metadata.put("year", point.year());
    metadata.put("metric_code", point.metricCode());
    metadata.put("metric_name", point.metricName());
    metadata.put("numeric_value", point.value());
    metadata.put("unit", safe(point.unit()));
    metadata.put("retrieval_path", "STRUCTURED_METRIC_GRAPH");
    String text =
        "银行："
            + point.bank()
            + "\n报告年度："
            + point.year()
            + "\n指标："
            + point.metricName()
            + "\n数值："
            + point.value()
            + safe(point.unit())
            + "\n原文证据："
            + safe(point.evidence());
    return new KnowledgeEvidence(
        "metric:" + point.bank() + ":" + point.year() + ":" + point.metricCode(),
        EvidenceSource.NEO4J,
        point.documentName(),
        text,
        1.0,
        metadata);
  }

  private String cleanJson(String value) {
    String text = safe(value).trim();
    if (text.startsWith("```")) {
      text = text.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
    }
    return text;
  }

  private static String safe(String value) {
    return value == null ? "" : value;
  }

  private record ExtractionItem(
      String vectorId,
      String bankName,
      Integer reportYear,
      String metricCode,
      String metricName,
      String rawValue,
      Double numericValue,
      String unit,
      String scope,
      String evidence,
      Boolean uncertain,
      String uncertaintyReason) {}

  private record RecallCandidate(
      RecalledMetricValue value, boolean uncertain, String reason) {}

  private record CanonicalValue(BigDecimal value, String unit) {}

  public record RecallOutcome(
      boolean handled,
      List<KnowledgeEvidence> evidence,
      boolean graphFailed,
      boolean vectorFailed) {
    static RecallOutcome notHandled() {
      return new RecallOutcome(false, List.of(), false, false);
    }
  }
}
