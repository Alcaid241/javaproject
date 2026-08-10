package com.javaai.langchain4j.knowledge.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.javaai.langchain4j.agent.orchestrator.AgentExecutionResult;
import com.javaai.langchain4j.agent.orchestrator.ExecutionStatus;
import com.javaai.langchain4j.agent.skill.SkillResult;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MetricCandidateResponseServiceTest {
  private final MetricCandidateResponseService service = new MetricCandidateResponseService();

  @Test
  void appendsDeterministicConfirmationPromptForUncertainCandidate() {
    Map<String, Object> candidate =
        Map.of(
            "metricName", "净利润",
            "rawValue", "225.46亿元",
            "unit", "亿元",
            "confidence", 0.87,
            "reason", "合并口径与母公司口径同时出现",
            "documentName", "上海银行2024年年度报告.pdf");
    SkillResult observation =
        SkillResult.success(
            "发现待确认候选", Map.of("uncertainCandidates", List.of(candidate)), List.of());
    AgentExecutionResult execution =
        new AgentExecutionResult(
            "execution-1", ExecutionStatus.COMPLETED, 1, 1, Map.of("step-1", observation), null);

    String answer = service.appendPendingCandidates("模型生成的正文", execution);

    assertTrue(answer.contains("指标：净利润"));
    assertTrue(answer.contains("数值：225.46亿元"));
    assertTrue(answer.contains("单位：亿元"));
    assertTrue(answer.contains("置信度：87.00%"));
    assertTrue(answer.contains("不确定原因：合并口径与母公司口径同时出现"));
    assertTrue(answer.contains("确认加入第1、2、3项"));
    assertTrue(answer.contains("请回复“不写入”或“不加入”"));
    assertTrue(answer.contains("当前未加入知识图谱"));
  }

  @Test
  void leavesAnswerUntouchedWhenThereAreNoCandidates() {
    AgentExecutionResult execution =
        new AgentExecutionResult(
            "execution-1", ExecutionStatus.COMPLETED, 1, 1, Map.of(), null);

    assertEquals("普通回答", service.appendPendingCandidates("普通回答", execution));
  }

  @Test
  void deduplicatesSameMetricValueAndKeepsHighestConfidenceCandidate() {
    Map<String, Object> lowerConfidence =
        Map.ofEntries(
            Map.entry("candidateId", "vector-1"),
            Map.entry("bank", "平安银行"),
            Map.entry("year", 2024),
            Map.entry("metricCode", "NPL_RATIO"),
            Map.entry("metricName", "不良贷款率"),
            Map.entry("rawValue", "1.06%"),
            Map.entry("numericValue", "1.0600"),
            Map.entry("unit", "%"),
            Map.entry("scope", "全行"),
            Map.entry("confidence", 0.81),
            Map.entry("reason", "候选一"),
            Map.entry("documentName", "平安银行2024年度报告.pdf"));
    Map<String, Object> higherConfidence =
        new java.util.LinkedHashMap<>(lowerConfidence);
    higherConfidence.put("candidateId", "vector-2");
    higherConfidence.put("numericValue", 1.06);
    higherConfidence.put("confidence", 0.8978);
    higherConfidence.put("reason", "候选二");
    SkillResult observation =
        SkillResult.success(
            "发现重复候选",
            Map.of("uncertainCandidates", List.of(lowerConfidence, higherConfidence)),
            List.of());
    AgentExecutionResult execution =
        new AgentExecutionResult(
            "execution-1", ExecutionStatus.COMPLETED, 1, 1, Map.of("step-1", observation), null);

    List<Map<String, Object>> candidates = service.candidates(execution);
    String answer = service.appendPendingCandidates("", execution);

    assertEquals(1, candidates.size());
    assertEquals("vector-2", candidates.get(0).get("candidateId"));
    assertEquals(1, answer.split("指标：不良贷款率", -1).length - 1);
    assertTrue(answer.contains("置信度：89.78%"));
  }

  @Test
  void appendsGraphCompletionNoticeAsTheLastSentence() {
    SkillResult observation =
        SkillResult.success("图谱已补全", Map.of("knowledgeGraphUpdated", true), List.of());
    AgentExecutionResult execution =
        new AgentExecutionResult(
            "execution-1", ExecutionStatus.COMPLETED, 1, 1, Map.of("step-1", observation), null);

    String answer = service.appendPendingCandidates("模型生成的正文", execution);

    assertTrue(answer.endsWith("该指标已接入知识图谱。"));
  }
}
