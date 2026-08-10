/** 文件职责：把查询召回的不确定指标候选确定性地呈现给用户。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.agent.orchestrator.AgentExecutionResult;
import com.javaai.langchain4j.agent.skill.SkillResult;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class MetricCandidateResponseService {

  public boolean hasPendingCandidates(AgentExecutionResult executionResult) {
    return !candidates(executionResult).isEmpty();
  }

  /**
   * 模型回答后追加不可省略的待确认区。这里只展示候选，不执行图谱写入。
   */
  public String appendPendingCandidates(String answer, AgentExecutionResult executionResult) {
    List<Map<String, Object>> candidates = candidates(executionResult);
    StringBuilder result = new StringBuilder(safe(answer).stripTrailing());
    if (!candidates.isEmpty()) {
      result.append("\n\n---\n发现以下尚未写入知识图谱的不确定候选：");
      for (int index = 0; index < candidates.size(); index++) {
        Map<String, Object> candidate = candidates.get(index);
        result
            .append("\n\n")
            .append(index + 1)
            .append(". 指标：")
            .append(value(candidate, "metricName"))
            .append("\n   数值：")
            .append(value(candidate, "rawValue"))
            .append("\n   单位：")
            .append(value(candidate, "unit"))
            .append("\n   置信度：")
            .append(confidence(candidate.get("confidence")))
            .append("\n   不确定原因：")
            .append(value(candidate, "reason"))
            .append("\n   来源文档：")
            .append(value(candidate, "documentName"));
      }
      result.append(
          "\n\n这些候选当前未加入知识图谱。回复“确认加入第1、2、3项”等明确指令后执行写入；"
              + "如不需要写入，请回复“不写入”或“不加入”。");
    }
    if (knowledgeGraphUpdated(executionResult)
        && !result.toString().stripTrailing().endsWith("该指标已接入知识图谱。")) {
      result.append("\n\n该指标已接入知识图谱。");
    }
    return result.toString();
  }

  private boolean knowledgeGraphUpdated(AgentExecutionResult executionResult) {
    if (executionResult == null || executionResult.observations() == null) return false;
    return executionResult.observations().values().stream()
        .anyMatch(result -> Boolean.TRUE.equals(result.data().get("knowledgeGraphUpdated")));
  }

  @SuppressWarnings("unchecked")
  List<Map<String, Object>> candidates(AgentExecutionResult executionResult) {
    if (executionResult == null || executionResult.observations() == null) return List.of();
    Map<String, Map<String, Object>> unique = new LinkedHashMap<>();
    for (SkillResult observation : executionResult.observations().values()) {
      Object raw = observation.data().get("uncertainCandidates");
      if (!(raw instanceof List<?> list)) continue;
      for (Object item : list) {
        if (!(item instanceof Map<?, ?> map)) continue;
        Map<String, Object> candidate = (Map<String, Object>) map;
        String key = candidateKey(candidate);
        Map<String, Object> current = unique.get(key);
        if (current == null || confidenceValue(candidate) > confidenceValue(current)) {
          unique.put(key, candidate);
        }
      }
    }
    return List.copyOf(unique.values());
  }

  /**
   * Candidate IDs identify vector hits, not business values. Deduplication therefore uses the
   * metric-value identity visible to the user while retaining distinct banks, periods, scopes and
   * source documents.
   */
  private String candidateKey(Map<String, Object> candidate) {
    String metric = canonical(candidate.get("metricCode"));
    if (metric.isBlank()) metric = canonical(candidate.get("metricName"));
    String numericValue = canonicalNumber(candidate.get("numericValue"));
    if (numericValue.isBlank()) numericValue = canonical(candidate.get("rawValue"));
    return String.join(
        "|",
        canonical(candidate.get("bank")),
        canonical(candidate.get("year")),
        metric,
        numericValue,
        canonical(candidate.get("unit")),
        canonical(candidate.get("scope")),
        canonical(candidate.get("documentName")));
  }

  private String canonicalNumber(Object value) {
    if (value == null || value.toString().isBlank()) return "";
    try {
      return new BigDecimal(value.toString()).stripTrailingZeros().toPlainString();
    } catch (NumberFormatException ignored) {
      return canonical(value);
    }
  }

  private String canonical(Object value) {
    return value == null
        ? ""
        : value.toString().strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
  }

  private double confidenceValue(Map<String, Object> candidate) {
    Object value = candidate.get("confidence");
    if (value instanceof Number number) return number.doubleValue();
    try {
      return value == null ? 0 : Double.parseDouble(value.toString());
    } catch (NumberFormatException ignored) {
      return 0;
    }
  }

  private String confidence(Object value) {
    if (value instanceof Number number) {
      return String.format(Locale.ROOT, "%.2f%%", number.doubleValue() * 100);
    }
    return value == null ? "未知" : value.toString();
  }

  private String value(Map<String, Object> candidate, String key) {
    Object value = candidate.get(key);
    return value == null || value.toString().isBlank() ? "未提供" : value.toString();
  }

  private String safe(String value) {
    return value == null ? "" : value;
  }
}
