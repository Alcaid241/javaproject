package com.javaai.langchain4j.agent.skill.builtin;

import com.javaai.langchain4j.knowledge.evidence.EvidenceSource;
import com.javaai.langchain4j.knowledge.evidence.KnowledgeEvidence;
import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import com.javaai.langchain4j.agent.tool.KnowledgeGraphMetricLookupTool;
import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.model.PendingMetricCandidate;
import com.javaai.langchain4j.knowledge.service.MetricQueryRecallService;
import com.javaai.langchain4j.knowledge.service.PendingMetricCandidateStore;
import java.math.BigDecimal;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Single fast-path skill for exact professional metric questions: Neo4j tool lookup first, vector
 * Top-K only on a graph miss, and user confirmation only for conflicting vector candidates.
 */
@Component
public class ProfessionalMetricQuerySkill implements AgentSkill {
  private static final Pattern YEAR_IN_QUESTION =
      Pattern.compile("(?<!\\d)(20\\d{2}|\\d{2})(?=\\s*(?:年|[、,，/和及与]))");
  private static final Pattern BANK_IN_QUESTION =
      Pattern.compile("(?:查一下|看一下|查询|查看|请问|查下|查|看)?\\s*([\\p{IsHan}]{2,12}银行)");
  private static final Pattern QUERY_ACTION =
      Pattern.compile("查|查询|查看|看|找");
  private final MetricQueryRecallService recallService;
  private final PendingMetricCandidateStore pendingStore;
  private final MetricDictionary metricDictionary;
  private final KnowledgeGraphMetricLookupTool graphLookupTool;

  public ProfessionalMetricQuerySkill(
      MetricQueryRecallService recallService,
      PendingMetricCandidateStore pendingStore,
      MetricDictionary metricDictionary,
      KnowledgeGraphMetricLookupTool graphLookupTool) {
    this.recallService = recallService;
    this.pendingStore = pendingStore;
    this.metricDictionary = metricDictionary;
    this.graphLookupTool = graphLookupTool;
  }

  @Override
  public String id() {
    return "knowledge.metric.lookup";
  }

  @Override
  public String description() {
    return "专业指标快速查询：Neo4j命中即返回，未命中才查向量并按歧义决定自动补图或人工确认";
  }

  @Override
  public TaskType taskType() {
    return TaskType.GRAPH_QUERY;
  }

  @Override
  public SkillResult execute(AtomicTask task, SkillContext context) {
    Optional<String> answer =
        execute(
            context.userId(),
            context.conversationId(),
            MetricQuery.from(context.userMessage(), task.input()));
    if (answer.isEmpty()) {
      return SkillResult.failure("查询缺少明确的银行、年度或指标", false);
    }
    String value = answer.get();
    List<PendingMetricCandidate> pending =
        value.startsWith("知识图谱未命中，向量库找到以下存在歧义的候选")
            ? pendingStore.find(context.userId(), context.conversationId())
            : List.of();
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("deterministicMetricLookup", true);
    data.put("hasUncertainCandidates", !pending.isEmpty());
    data.put("uncertainCandidates", pending.stream().map(this::candidateData).toList());
    data.put("knowledgeGraphUpdated", value.contains("并已自动写入知识图谱"));
    return SkillResult.success(value, data, List.of(value));
  }

  public Optional<String> execute(Long userId, Long conversationId, MetricQuery query) {
    query = normalizeQuery(query);
    if (query == null || !query.isExact()) return Optional.empty();
    List<BankMetricPoint> graphPoints = graphLookupTool.lookup(userId, query);
    int expected = query.banks().size() * query.years().size() * query.metricCodes().size();
    if (graphPoints.size() >= expected) {
      return Optional.of(graphAnswer(graphPoints));
    }
    if (!graphPoints.isEmpty()) {
      return Optional.of(resolvePartialGraphMiss(userId, conversationId, query, graphPoints));
    }
    return Optional.of("LLM-Wiki知识图谱未找到该指标。");
  }

  /** 保留批量图谱命中，并只为银行×年度×指标笛卡尔积中缺失的组合执行向量补全。 */
  private String resolvePartialGraphMiss(
      Long userId, Long conversationId, MetricQuery query, List<BankMetricPoint> graphPoints) {
    List<String> answers = new java.util.ArrayList<>(graphPoints.stream().map(this::graphAnswerLine).toList());
    List<PendingMetricCandidate> pending = new java.util.ArrayList<>();
    java.util.Set<String> found =
        graphPoints.stream()
            .map(point -> combinationKey(point.bank(), point.year(), point.metricCode()))
            .collect(java.util.stream.Collectors.toSet());
    for (String bank : query.banks()) {
      for (Integer year : query.years()) {
        for (String metricCode : query.metricCodes()) {
          if (found.contains(combinationKey(bank, year, metricCode))) continue;
          String metricName =
              metricDictionary.findByCode(metricCode)
                  .map(definition -> definition.canonicalName())
                  .orElse(metricCode);
          MetricQuery missing =
              new MetricQuery(
                  query.question(), List.of(bank), List.of(year), List.of(metricCode), List.of(metricName));
          answers.add("**" + bank + year + "年" + metricName + "**：LLM-Wiki知识图谱未找到该指标。");
        }
      }
    }
    if (!pending.isEmpty()) {
      pendingStore.save(userId, conversationId, pending);
      answers.add(clarification(pending));
    }
    return String.join("\n", answers);
  }

  private String combinationKey(String bank, Integer year, String metricCode) {
    return normalizeBank(bank) + "|" + year + "|" + text(metricCode).trim().toUpperCase(java.util.Locale.ROOT);
  }

  /** Hard route: an explicit query action (A) and a concrete dictionary metric term (B). */
  public boolean matches(String message) {
    String value = text(message);
    if (!QUERY_ACTION.matcher(value).find()) return false;
    return metricDictionary.definitions().stream()
        .anyMatch(
            metric ->
                value.contains(metric.canonicalName())
                    || metric.aliases().stream().anyMatch(value::contains));
  }

  /** The perception model may emit 24 or drop it as out of range; resolve it before tool lookup. */
  private MetricQuery normalizeQuery(MetricQuery query) {
    if (query == null) return null;
    List<Integer> years =
        query.years().stream()
            .map(year -> year >= 0 && year < 100 ? 2000 + year : year)
            .filter(year -> year >= 1900 && year <= 2100)
            .distinct()
            .toList();
    if (years.isEmpty()) {
      Matcher matcher = YEAR_IN_QUESTION.matcher(query.question());
      List<Integer> parsedYears = new java.util.ArrayList<>();
      while (matcher.find()) {
        int parsed = Integer.parseInt(matcher.group(1));
        parsedYears.add(parsed < 100 ? 2000 + parsed : parsed);
      }
      years = parsedYears.stream().distinct().toList();
    }
    List<String> banks = query.banks().stream().map(this::normalizeBank).distinct().toList();
    if (banks.isEmpty()) {
      Matcher bank = BANK_IN_QUESTION.matcher(query.question());
      List<String> parsedBanks = new java.util.ArrayList<>();
      while (bank.find()) parsedBanks.add(normalizeBank(bank.group(1)));
      banks = parsedBanks.stream().filter(value -> !value.isBlank()).distinct().toList();
    }
    List<String> metricCodes = query.metricCodes();
    List<String> metricNames = query.metricNames();
    if (metricCodes.isEmpty()) {
      var matched =
          metricDictionary.definitions().stream()
              .filter(
                  metric ->
                      query.question().contains(metric.canonicalName())
                          || metric.aliases().stream().anyMatch(query.question()::contains))
              .toList();
      metricCodes = matched.stream().map(metric -> metric.code()).distinct().toList();
      metricNames = matched.stream().map(metric -> metric.canonicalName()).distinct().toList();
    }
    return new MetricQuery(
        query.question(),
        banks,
        years,
        metricCodes,
        metricNames);
  }

  private String normalizeBank(String value) {
    return text(value).trim().replace("股份有限公司", "").replace("有限公司", "");
  }

  private String graphAnswerLine(BankMetricPoint point) {
    return "**"
        + point.bank()
        + point.year()
        + "年"
        + point.metricName()
        + "为"
        + number(point.value())
        + point.unit()
        + "**"
        + "（数据来源：《"
        + point.documentName()
        + "》；原文证据："
        + evidenceText(point.evidence())
        + "）。";
  }

  private String graphAnswer(List<BankMetricPoint> points) {
    Map<String, List<BankMetricPoint>> groups = points.stream().collect(
        java.util.stream.Collectors.groupingBy(
            point -> normalizeBank(point.bank()) + "|" + point.year() + "|" + point.metricCode(),
            LinkedHashMap::new,
            java.util.stream.Collectors.toList()));
    List<String> answers = new java.util.ArrayList<>();
    for (List<BankMetricPoint> group : groups.values()) {
      if (group.size() == 1) {
        answers.add(graphAnswerLine(group.get(0)));
        continue;
      }
      BankMetricPoint first = group.get(0);
      String observations = group.stream()
          .map(point -> "- 候选观测值：" + number(point.value()) + point.unit()
              + "\n  原文证据：" + evidenceText(point.evidence())
              + "\n  来源文档：《" + point.documentName() + "》")
          .distinct()
          .collect(java.util.stream.Collectors.joining("\n"));
      String documents = group.stream().map(BankMetricPoint::documentName).distinct()
          .map(name -> "《" + name + "》").collect(java.util.stream.Collectors.joining("、"));
      answers.add("**" + first.bank() + first.year() + "年" + first.metricName()
          + "检索到多个候选记录。以下数值字段只是图谱索引，不代表它们都是精确值；"
          + "必须由回答模型逐项阅读原文证据中的限定词，判断其属于精确值、边界、约数或定性描述：**\n"
          + observations + "\n数据来源：" + documents + "。");
    }
    return String.join("\n", answers);
  }

  private String evidenceText(String evidence) {
    String value = text(evidence).trim();
    return value.isBlank() ? "未提供原文证据" : value;
  }

  private String answerLine(KnowledgeEvidence evidence) {
    Map<String, Object> metadata = evidence.metadata();
    String bank = text(metadata.get("bank"));
    String year = text(metadata.get("year"));
    String metric = text(metadata.get("metric_name"));
    String value =
        evidence.source() == EvidenceSource.NEO4J
            ? number(metadata.get("numeric_value")) + text(metadata.get("unit"))
            : number(metadata.get("numeric_value")) + text(metadata.get("unit"));
    String completion =
        "COMPLETED".equals(metadata.get("graph_completion")) ? "，并已自动写入知识图谱" : "";
    return "**"
        + bank
        + year
        + "年"
        + metric
        + "为"
        + value
        + "**"
        + completion
        + "（数据来源：《"
        + evidence.documentName()
        + "》）。";
  }

  private String clarification(List<PendingMetricCandidate> candidates) {
    StringBuilder answer = new StringBuilder("知识图谱未命中，向量库找到以下存在歧义的候选，请确认：");
    for (int index = 0; index < candidates.size(); index++) {
      PendingMetricCandidate item = candidates.get(index);
      answer.append("\n\n").append(index + 1).append(". 指标：").append(item.metricName())
          .append("\n   数值：").append(item.rawValue())
          .append("\n   单位：").append(item.unit())
          .append("\n   不确定原因：").append(item.uncertaintyReason())
          .append("\n   来源文档：").append(item.documentName());
    }
    return answer.append("\n\n回复“确认加入第1项”等指令后写入；拒绝请回复“不写入”或“不加入”。").toString();
  }

  private PendingMetricCandidate pending(KnowledgeEvidence item) {
    Map<String, Object> value = item.metadata();
    return new PendingMetricCandidate(
        text(value.getOrDefault("vector_id", item.id())), text(value.get("bank")), integer(value.get("year")),
        text(value.get("metric_code")), text(value.get("metric_name")), text(value.get("raw_value")),
        decimal(value.get("numeric_value")), text(value.get("unit")), text(value.get("scope")),
        text(value.get("evidence")), text(value.get("source")), item.documentName(), item.score(),
        text(value.get("uncertainty_reason")));
  }

  private Map<String, Object> candidateData(PendingMetricCandidate candidate) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("candidateId", candidate.candidateId());
    data.put("bank", candidate.bankName());
    data.put("year", candidate.reportYear());
    data.put("metricCode", candidate.metricCode());
    data.put("metricName", candidate.metricName());
    data.put("rawValue", candidate.rawValue());
    data.put("numericValue", candidate.numericValue());
    data.put("unit", candidate.unit());
    data.put("scope", candidate.scope());
    data.put("confidence", candidate.confidence());
    data.put("reason", candidate.uncertaintyReason());
    data.put("documentName", candidate.documentName());
    data.put("source", candidate.source());
    data.put("evidence", candidate.evidence());
    return Map.copyOf(data);
  }

  private Integer integer(Object value) {
    return value instanceof Number number ? number.intValue() : Integer.valueOf(text(value));
  }

  private Double decimal(Object value) {
    return value instanceof Number number ? number.doubleValue() : Double.valueOf(text(value));
  }

  private String number(Object value) {
    if (value == null) return "";
    return new BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
  }

  private String text(Object value) {
    return value == null ? "" : value.toString();
  }
}
