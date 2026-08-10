/** 文件职责：把查询召回抽取出的高置信度指标值幂等补入 Neo4j。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.metric.BankMetricDefinition;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.metric.MetricValueUnitNormalizer;
import com.javaai.langchain4j.knowledge.model.RecalledMetricValue;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.math.BigDecimal;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class MetricGraphCompletionService {
  private static final double MIN_SCORE = 0.8;
  private static final Pattern RAW_AMOUNT =
      Pattern.compile("([-+]?\\d[\\d,]*(?:\\.\\d+)?)\\s*(亿元|百万元|万元|千元|元)");

  private final KnowledgeGraphRepository graphRepository;
  private final MetricDictionary metricDictionary;

  public MetricGraphCompletionService(
      KnowledgeGraphRepository graphRepository, MetricDictionary metricDictionary) {
    this.graphRepository = graphRepository;
    this.metricDictionary = metricDictionary;
  }

  public CompletionResult complete(Long userId, List<RecalledMetricValue> values) {
    return complete(userId, values, false);
  }

  public CompletionResult completeConfirmedByUser(Long userId, List<RecalledMetricValue> values) {
    return complete(userId, values, true);
  }

  private CompletionResult complete(
      Long userId, List<RecalledMetricValue> values, boolean confirmedByUser) {
    if (values == null || values.isEmpty()) return new CompletionResult(0, 0);
    int written = 0;
    int skipped = 0;
    for (RecalledMetricValue candidate : values) {
      BankMetricDefinition metric = definition(candidate);
      if (!eligible(candidate) || metric == null) {
        skipped++;
        continue;
      }
      RecalledMetricValue value = normalizeForGraph(candidate);
      String documentName = value.documentName().trim();
      String documentId =
          graphRepository
              .findDocumentId(userId, documentName)
              .orElseGet(
                  () ->
                      UUID.nameUUIDFromBytes(
                              ("query-document:" + documentName).getBytes(StandardCharsets.UTF_8))
                          .toString());
      String bankId = stableId("bank:" + value.bankName());
      String periodId = stableId("period:" + value.reportYear());
      String valueId =
          stableId(
              "query-metric-value:"
                  + documentId
                  + ":"
                  + value.bankName()
                  + ":"
                  + value.reportYear()
                  + ":"
                  + metric.code()
                  + ":"
                  + safe(value.scope())
                  + ":"
                  + value.numericValue()
                  + ":"
                  + safe(value.unit())
                  + ":"
                  + stableId(value.evidence()));
      if (confirmedByUser) {
        graphRepository.mergeUserConfirmedBankMetric(
            documentId, bankId, periodId, valueId, value, metric, userId);
      } else {
        graphRepository.mergeRecalledBankMetric(
            documentId, bankId, periodId, valueId, value, metric, userId);
      }
      if (!graphRepository.metricValueExists(valueId)) {
        throw new IllegalStateException("指标值写入后未通过图谱关系链回查: " + valueId);
      }
      written++;
    }
    return new CompletionResult(written, skipped);
  }

  private BankMetricDefinition definition(RecalledMetricValue value) {
    return metricDictionary
        .findByCode(value == null ? null : value.metricCode())
        .orElseGet(
            () -> {
              if (value == null) return null;
              List<BankMetricDefinition> matches = metricDictionary.findByAlias(value.metricName());
              return matches.size() == 1 ? matches.get(0) : null;
            });
  }

  private boolean eligible(RecalledMetricValue value) {
    return value != null
        && value.vectorScore() >= MIN_SCORE
        && value.numericValue() != null
        && value.reportYear() != null
        && present(value.vectorId())
        && present(value.bankName())
        && present(value.metricName())
        && present(value.rawValue())
        && present(value.evidence())
        && present(value.documentName());
  }

  /**
   * Keep recalled candidates in their disclosed units for user clarification, and normalize only
   * the value persisted to Neo4j. Raw value and evidence remain untouched for auditability.
   */
  private RecalledMetricValue normalizeForGraph(RecalledMetricValue value) {
    BigDecimal disclosedValue = null;
    String disclosedUnit = value.unit();
    Matcher raw = RAW_AMOUNT.matcher(safe(value.rawValue()));
    if (raw.find()) {
      disclosedValue = new BigDecimal(raw.group(1).replace(",", ""));
      disclosedUnit = raw.group(2);
    }
    var normalized =
        disclosedValue == null
            ? MetricValueUnitNormalizer.normalize(value.numericValue(), value.unit())
            : MetricValueUnitNormalizer.normalize(disclosedValue, disclosedUnit);
    if (normalized.value() == null) return value;
    BigDecimal current = BigDecimal.valueOf(value.numericValue());
    if (normalized.unit().equals(safe(value.unit()))
        && normalized.value().compareTo(current) == 0) return value;
    return new RecalledMetricValue(
        value.vectorId(),
        value.bankName(),
        value.reportYear(),
        value.metricCode(),
        value.metricName(),
        value.rawValue(),
        normalized.value().doubleValue(),
        normalized.unit(),
        value.scope(),
        value.evidence(),
        value.source(),
        value.documentName(),
        value.vectorScore());
  }

  private boolean present(String value) {
    return value != null && !value.isBlank();
  }

  private String safe(String value) {
    return value == null ? "" : value.trim();
  }

  private String stableId(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException("无法生成查询补全图谱标识", exception);
    }
  }

  public record CompletionResult(int written, int skipped) {}
}
