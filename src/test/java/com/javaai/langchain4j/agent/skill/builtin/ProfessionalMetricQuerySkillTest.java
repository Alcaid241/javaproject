package com.javaai.langchain4j.agent.skill.builtin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.javaai.langchain4j.knowledge.evidence.*;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.service.*;
import com.javaai.langchain4j.agent.tool.KnowledgeGraphMetricLookupTool;
import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class ProfessionalMetricQuerySkillTest {
  private final MetricDictionary dictionary = new MetricDictionary(new ObjectMapper());
  private final MetricQuery query =
      new MetricQuery("平安银行2024年净利润", List.of("平安银行"), List.of(2024),
          List.of("NET_PROFIT"), List.of("净利润"));

  @Test
  void returnsNeo4jToolResultWithoutModelRewrite() {
    MetricQueryRecallService recall = mock(MetricQueryRecallService.class);
    PendingMetricCandidateStore store = mock(PendingMetricCandidateStore.class);
    KnowledgeEvidence graph = new KnowledgeEvidence("id", EvidenceSource.NEO4J, "年报.pdf", "",
        1, Map.of("bank", "平安银行", "year", 2024, "metric_name", "净利润",
            "numeric_value", 494842, "unit", "百万元"));
    when(recall.recallFromVectorAfterGraphMiss(1L, query))
        .thenReturn(new MetricQueryRecallService.RecallOutcome(true, List.of(graph), false, false));

    String answer = skill(recall, store).execute(1L, 2L, query).orElseThrow();

    assertEquals("**平安银行2024年净利润为494842百万元**（数据来源：《年报.pdf》）。", answer);
    verifyNoInteractions(store);
  }

  @Test
  void resolvesTwoDigitYearBeforeNeo4jToolLookup() {
    MetricQueryRecallService recall = mock(MetricQueryRecallService.class);
    PendingMetricCandidateStore store = mock(PendingMetricCandidateStore.class);
    MetricQuery abbreviated =
        new MetricQuery("平安银行24年净利润", List.of("平安银行股份有限公司"), List.of(),
            List.of("NET_PROFIT"), List.of("净利润"));
    KnowledgeEvidence graph = new KnowledgeEvidence("id", EvidenceSource.NEO4J, "年报.pdf", "", 1,
        Map.of("bank", "平安银行", "year", 2024, "metric_name", "净利润",
            "numeric_value", 494842, "unit", "百万元"));
    when(recall.recallFromVectorAfterGraphMiss(
            eq(1L),
            argThat(value -> value.years().equals(List.of(2024))
                && value.banks().equals(List.of("平安银行")))))
        .thenReturn(new MetricQueryRecallService.RecallOutcome(true, List.of(graph), false, false));

    assertTrue(skill(recall, store).execute(1L, 2L, abbreviated).isPresent());
  }

  @Test
  void resolvesMissingPerceptionFieldsFromOriginalQuestion() {
    MetricQueryRecallService recall = mock(MetricQueryRecallService.class);
    PendingMetricCandidateStore store = mock(PendingMetricCandidateStore.class);
    MetricQuery incomplete =
        new MetricQuery("查询 平安银行24年净利润", List.of(), List.of(), List.of(), List.of());
    KnowledgeEvidence graph = new KnowledgeEvidence("id", EvidenceSource.NEO4J, "年报.pdf", "", 1,
        Map.of("bank", "平安银行", "year", 2024, "metric_name", "净利润",
            "numeric_value", 494842, "unit", "百万元"));
    when(recall.recallFromVectorAfterGraphMiss(
            eq(1L),
            argThat(value -> value.banks().equals(List.of("平安银行"))
                && value.years().equals(List.of(2024))
                && value.metricCodes().equals(List.of("NET_PROFIT")))))
        .thenReturn(new MetricQueryRecallService.RecallOutcome(true, List.of(graph), false, false));

    assertTrue(skill(recall, store)
        .execute(1L, 2L, incomplete).isPresent());
  }

  @Test
  void resolvesMultipleBanksAndYearsFromOriginalQuestionPrimary() {
    MetricQueryRecallService recall = mock(MetricQueryRecallService.class);
    PendingMetricCandidateStore store = mock(PendingMetricCandidateStore.class);
    MetricQuery incomplete =
        new MetricQuery("查下上海银行、平安银行23、24年净利润", List.of(), List.of(), List.of(), List.of());
    when(recall.recallFromVectorAfterGraphMiss(
            eq(1L),
            argThat(value -> value.banks().equals(List.of("上海银行", "平安银行"))
                && value.years().equals(List.of(2023, 2024))
                && value.metricCodes().equals(List.of("NET_PROFIT")))))
        .thenReturn(new MetricQueryRecallService.RecallOutcome(true, List.of(), false, false));

    assertEquals("知识图谱和向量库均未找到该指标。",
        skill(recall, store).execute(1L, 2L, incomplete).orElseThrow());
  }

  @Test
  void resolvesMultipleBanksAndYearsFromOriginalQuestion() {
    MetricQueryRecallService recall = mock(MetricQueryRecallService.class);
    PendingMetricCandidateStore store = mock(PendingMetricCandidateStore.class);
    MetricQuery incomplete =
        new MetricQuery("查下上海银行、平安银行23、24年净利润", List.of(), List.of(), List.of(), List.of());
    when(recall.recallFromVectorAfterGraphMiss(
            eq(1L),
            argThat(value -> value.banks().equals(List.of("上海银行", "平安银行"))
                && value.years().equals(List.of(2023, 2024))
                && value.metricCodes().equals(List.of("NET_PROFIT")))))
        .thenReturn(new MetricQueryRecallService.RecallOutcome(true, List.of(), false, false));

    assertEquals("知识图谱和向量库均未找到该指标。",
        skill(recall, store).execute(1L, 2L, incomplete).orElseThrow());
  }

  @Test
  void storesOnlyAmbiguousVectorCandidateForConfirmation() {
    MetricQueryRecallService recall = mock(MetricQueryRecallService.class);
    PendingMetricCandidateStore store = mock(PendingMetricCandidateStore.class);
    KnowledgeEvidence vector = new KnowledgeEvidence("v1", EvidenceSource.VECTOR, "年报.pdf", "",
        .9, Map.ofEntries(Map.entry("bank", "平安银行"), Map.entry("year", 2024),
            Map.entry("metric_code", "NET_PROFIT"), Map.entry("metric_name", "净利润"),
            Map.entry("raw_value", "445.08亿元"), Map.entry("numeric_value", 445.08),
            Map.entry("unit", "亿元"), Map.entry("requires_user_confirmation", true),
            Map.entry("uncertainty_reason", "候选值冲突"), Map.entry("vector_id", "v1")));
    when(recall.recallFromVectorAfterGraphMiss(1L, query))
        .thenReturn(new MetricQueryRecallService.RecallOutcome(true, List.of(vector), false, false));

    String answer = skill(recall, store).execute(1L, 2L, query).orElseThrow();

    assertTrue(answer.contains("存在歧义"));
    verify(store).save(eq(1L), eq(2L), argThat(values -> values.size() == 1));
  }

  @Test
  void hardRouteRequiresBothActionAndDictionaryMetric() {
    MetricQueryRecallService recall = mock(MetricQueryRecallService.class);
    PendingMetricCandidateStore store = mock(PendingMetricCandidateStore.class);
    ProfessionalMetricQuerySkill skill = skill(recall, store);

    assertTrue(skill.matches("查下平安银行24年净利润"));
    assertTrue(skill.matches("看一下不良贷款率"));
    assertTrue(skill.matches("分析净息差"));
    assertFalse(skill.matches("平安银行24年净利润"));
    assertFalse(skill.matches("查一下平安银行年报"));
  }

  private ProfessionalMetricQuerySkill skill(
      MetricQueryRecallService recall, PendingMetricCandidateStore store) {
    KnowledgeGraphMetricLookupTool graphTool = mock(KnowledgeGraphMetricLookupTool.class);
    when(graphTool.lookup(anyLong(), any())).thenReturn(List.of());
    return new ProfessionalMetricQuerySkill(recall, store, dictionary, graphTool);
  }
}
