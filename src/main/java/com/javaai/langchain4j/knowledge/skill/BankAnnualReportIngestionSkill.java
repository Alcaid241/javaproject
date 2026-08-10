/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.knowledge.skill;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.mcp.McpToolClient;
import com.javaai.langchain4j.mcp.McpToolRequest;
import com.javaai.langchain4j.mcp.McpToolResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Bank annual-report preprocessing Skill used by the upload ingestion pipeline, never by user-query
 * planning.
 */
@Component
public class BankAnnualReportIngestionSkill implements KnowledgeIngestionSkill {
  private static final Logger log = LoggerFactory.getLogger(BankAnnualReportIngestionSkill.class);
  private static final List<String> SECTIONS = List.of("1.3", "1.4", "1.5");

  private final McpToolClient parser;
  private final ObjectMapper json;
  private final MetricDictionary metrics;
  private final AnnualReportMetricCandidateValidator validator;
  private final AnnualReportMetricCandidateStore candidateStore;
  private final String toolName;
  private final String parserDocumentRoot;
  private final boolean enabled;

  public BankAnnualReportIngestionSkill(
      @Qualifier("mcpSseToolClient") McpToolClient parser,
      ObjectMapper json,
      MetricDictionary metrics,
      AnnualReportMetricCandidateValidator validator,
      AnnualReportMetricCandidateStore candidateStore,
      @Value("${annual-report.ingestion.enabled:true}") boolean enabled,
      @Value("${annual-report.mcp.tool-name:annual_report.extract_metrics}") String toolName,
      @Value("${annual-report.mcp.document-root:}") String parserDocumentRoot) {
    this.parser = parser;
    this.json = json;
    this.metrics = metrics;
    this.validator = validator;
    this.candidateStore = candidateStore;
    this.enabled = enabled;
    this.toolName = toolName;
    this.parserDocumentRoot = parserDocumentRoot == null ? "" : parserDocumentRoot.trim();
  }

  @Override
  public String id() {
    return "knowledge.bank-annual-report.ingest";
  }

  @Override
  public int priority() {
    return 100;
  }

  @Override
  public boolean supports(KnowledgeDocumentTask document) {
    String name =
        document == null || document.getFileName() == null
            ? ""
            : document.getFileName().toLowerCase(Locale.ROOT);
    return enabled && name.endsWith(".pdf");
  }

  @Override
  public Optional<PreparedIngestionDocument> execute(KnowledgeDocumentTask document) {
    if (!supports(document)) return Optional.empty();
    long started = System.nanoTime();
    try {
      McpToolResult response = parser.call(toolName, request(document));
      if (!response.success()) {
        throw new IllegalStateException("年报Python摄取Skill调用失败: " + response.error());
      }
      Map<String, Object> payload = unwrap(response.content());
      String status = String.valueOf(payload.getOrDefault("status", "COMPLETED"));
      if ("OCR_REQUIRED".equals(status) || "OCR_UNAVAILABLE".equals(status)) {
        throw new IllegalStateException(
            "Annual-report OCR is required but unavailable: "
                + map(payload.get("coverage")).getOrDefault("ocrError", status));
      }
      List<Map<String, Object>> records = maps(payload.get("records"));
      if (records.isEmpty()) {
        candidateStore.replace(document.getId(), document.getUserId(), List.of());
        throw new IllegalStateException("Annual-report parser returned no metric candidates");
      }
      List<ValidatedMetricCandidate> candidates =
          validator.validate(document.getFileName(), records);
      candidateStore.replace(document.getId(), document.getUserId(), candidates);
      List<ValidatedMetricCandidate> valid =
          candidates.stream()
              .filter(item -> item.status() == ValidatedMetricCandidate.Status.VALID)
              .toList();
      if (valid.isEmpty()) throw new IllegalStateException("No metric candidate passed validation");
      String text = validatedEvidenceText(document.getFileName(), valid);
      Map<String, Object> metadata = new LinkedHashMap<>();
      metadata.put("status", status);
      metadata.put("routing", map(payload.get("routing")));
      metadata.put("coverage", map(payload.get("coverage")));
      metadata.put("timing", map(payload.get("timing")));
      metadata.put("records", records.size());
      metadata.put("validRecords", valid.size());
      metadata.put(
          "conflictRecords",
          candidates.stream()
              .filter(item -> item.status() == ValidatedMetricCandidate.Status.CONFLICT)
              .count());
      metadata.put(
          "uncertainRecords",
          candidates.stream()
              .filter(
                  item ->
                      item.status() != ValidatedMetricCandidate.Status.VALID
                          && item.status() != ValidatedMetricCandidate.Status.REJECTED)
              .count());
      metadata.put(
          "rejectedRecords",
          candidates.stream()
              .filter(item -> item.status() == ValidatedMetricCandidate.Status.REJECTED)
              .count());
      metadata.put("durationMs", elapsed(started));
      log.info(
          "年报摄取Skill完成: taskId={}, records={}, durationMs={}",
          document.getId(),
          records.size(),
          metadata.get("durationMs"));
      // 年报专用链路只消费 Python 在目标章节内召回的指标原文证据，禁止回到全文解析。
      return Optional.of(new PreparedIngestionDocument(text, id(), metadata, true));
    } catch (RuntimeException error) {
      throw error;
    } catch (Exception error) {
      throw new IllegalStateException("年报Python摄取Skill异常: " + readable(error), error);
    }
  }

  private McpToolRequest request(KnowledgeDocumentTask document) {
    Map<String, Object> arguments = new LinkedHashMap<>();
    arguments.put("documentId", document.getId().toString());
    arguments.put("fileUri", parserFileUri(document));
    arguments.put("fileName", document.getFileName());
    arguments.put("sections", SECTIONS);
    arguments.put("metricCodes", List.of());
    arguments.put("metricCatalog", metricCatalog());
    // 必须通过书签或打印目录同时定位两个目标章节；定位失败即报错，禁止全文回退。
    arguments.put("scanMode", "chapters");
    arguments.put("ocrEnabled", true);
    return new McpToolRequest(
        "ingest bank annual report metric evidence",
        document.getId().toString(),
        10_000,
        arguments);
  }

  private String parserFileUri(KnowledgeDocumentTask document) {
    if (parserDocumentRoot.isBlank()) return document.getStoredPath().toUri().toString();
    String root = parserDocumentRoot.endsWith("/") ? parserDocumentRoot : parserDocumentRoot + "/";
    String relative = document.getUserId() + "/" + document.getStoredPath().getFileName();
    return java.net.URI.create(root).resolve(relative).toString();
  }

  private List<Map<String, Object>> metricCatalog() {
    return metrics.definitions().stream()
        .map(metric -> metricCatalogItem(metric))
        .toList();
  }

  private Map<String, Object> metricCatalogItem(
      com.javaai.langchain4j.knowledge.metric.BankMetricDefinition metric) {
    String unit = metric.unit() == null ? "" : metric.unit();
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("code", metric.code());
    item.put("name", metric.canonicalName());
    item.put("aliases", metric.aliases());
    item.put("unit", unit);
    item.put("scope", metric.scopeDescription() == null ? "" : metric.scopeDescription());
    item.put("valueType", metricValueType(unit));
    item.put("allowedUnits", allowedUnits(unit));
    return item;
  }

  private String metricValueType(String unit) {
    if ("%".equals(unit)) return "PERCENTAGE";
    if ("元/股".equals(unit)) return "PER_SHARE";
    if (unit.endsWith("元")) return "AMOUNT";
    if (unit.endsWith("户")) return "COUNT_ACCOUNT";
    if (unit.endsWith("人") || unit.endsWith("名")) return "COUNT_PERSON";
    return "NUMBER";
  }

  private List<String> allowedUnits(String unit) {
    return switch (metricValueType(unit)) {
      case "AMOUNT" -> List.of("元", "千元", "万元", "百万元", "亿元");
      case "PERCENTAGE" -> List.of("%", "个百分点", "个基点");
      case "PER_SHARE" -> List.of("元/股");
      case "COUNT_ACCOUNT" -> List.of("户", "万户", "亿户");
      case "COUNT_PERSON" -> List.of("人", "名", "万人", "万名");
      default -> unit.isBlank() ? List.of() : List.of(unit);
    };
  }

  private String validatedEvidenceText(String fileName, List<ValidatedMetricCandidate> records) {
    StringBuilder text = new StringBuilder();
    for (ValidatedMetricCandidate record : records) {
      text.append("来源文件: ")
          .append(fileName)
          .append('\n')
          .append("PDF页码: ")
          .append(record.page())
          .append('\n')
          .append("报告年度: ")
          .append(record.reportYear())
          .append('\n')
          .append("指标代码: ")
          .append(record.metricCode())
          .append('\n')
          .append("指标名称: ")
          .append(record.metricName())
          .append('\n')
          .append("标准化数值: ")
          .append(record.normalizedValue())
          .append(record.normalizedUnit())
          .append('\n')
          .append("统计口径: ")
          .append(record.scope())
          .append('\n')
          .append("证据来源: ")
          .append(record.evidenceSource())
          .append('\n')
          .append("原文证据: ")
          .append(record.evidence())
          .append("\n\n");
    }
    return text.toString().trim();
  }

  private String evidenceText(String fileName, List<Map<String, Object>> records) {
    StringBuilder text = new StringBuilder();
    for (Map<String, Object> record : records) {
      text.append("来源文件: ")
          .append(value(record, "source", fileName))
          .append('\n')
          .append("PDF页码: ")
          .append(value(record, "page", "未知"))
          .append('\n')
          .append("所属章节: ")
          .append(value(record, "section", "未知"))
          .append('\n')
          .append("指标代码: ")
          .append(value(record, "metricCode", ""))
          .append('\n')
          .append("指标名称: ")
          .append(value(record, "metricName", ""))
          .append('\n')
          .append("匹配关键词: ")
          .append(value(record, "matchedKeyword", ""))
          .append('\n')
          .append("披露单位: ")
          .append(value(record, "unit", ""))
          .append('\n')
          .append("口径提示: ")
          .append(value(record, "scope", ""))
          .append('\n')
          .append("原文证据: ")
          .append(value(record, "evidence", ""))
          .append("\n\n");
    }
    return text.toString().trim();
  }

  private Map<String, Object> unwrap(String content) throws Exception {
    if (content == null || content.isBlank()) throw new IllegalArgumentException("MCP返回空结果");
    Object current = json.readValue(content, Object.class);
    for (int depth = 0; depth < 5; depth++) {
      if (current instanceof String text) {
        current = json.readValue(text, Object.class);
        continue;
      }
      if (!(current instanceof Map<?, ?> raw)) break;
      Map<String, Object> map = stringMap(raw);
      if (map.containsKey("records")) return map;
      Object result = map.get("result");
      if (result instanceof Map<?, ?> nested) {
        Map<String, Object> typed = stringMap(nested);
        if (Boolean.FALSE.equals(typed.get("success")))
          throw new IllegalArgumentException(String.valueOf(typed.get("error")));
        current = typed.containsKey("content") ? typed.get("content") : typed;
        continue;
      }
      if (map.containsKey("content")) {
        current = map.get("content");
        continue;
      }
      return map;
    }
    throw new IllegalArgumentException("无法识别MCP年报解析结果");
  }

  private List<Map<String, Object>> maps(Object value) {
    if (!(value instanceof List<?> list)) return List.of();
    List<Map<String, Object>> result = new ArrayList<>();
    for (Object item : list) if (item instanceof Map<?, ?> map) result.add(stringMap(map));
    return List.copyOf(result);
  }

  private Map<String, Object> map(Object value) {
    return value instanceof Map<?, ?> raw ? stringMap(raw) : Map.of();
  }

  private Map<String, Object> stringMap(Map<?, ?> raw) {
    Map<String, Object> result = new LinkedHashMap<>();
    raw.forEach((key, value) -> result.put(String.valueOf(key), value));
    return result;
  }

  private String value(Map<String, Object> record, String key, String fallback) {
    Object value = record.get(key);
    return value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value);
  }

  private long elapsed(long started) {
    return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
  }

  private String readable(Throwable error) {
    Throwable current = error;
    while (current.getCause() != null) current = current.getCause();
    return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
  }
}
