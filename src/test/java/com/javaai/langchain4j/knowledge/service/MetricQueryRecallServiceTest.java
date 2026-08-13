package com.javaai.langchain4j.knowledge.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.assistant.MetricValueRecallExtractor;
import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import com.javaai.langchain4j.knowledge.model.VectorRecallMatch;
import com.javaai.langchain4j.knowledge.repository.BankMetricSeriesRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MetricQueryRecallServiceTest {
  private BankMetricSeriesRepository repository;
  private KnowledgeVectorRetriever vectors;
  private MetricValueRecallExtractor extractor;
  private MetricGraphCompletionService graphCompletion;
  private MetricQueryRecallService service;
  private MetricQuery query;

  @BeforeEach
  void setUp() {
    repository = mock(BankMetricSeriesRepository.class);
    vectors = mock(KnowledgeVectorRetriever.class);
    extractor = mock(MetricValueRecallExtractor.class);
    graphCompletion = mock(MetricGraphCompletionService.class);
    service =
        new MetricQueryRecallService(
            repository, vectors, extractor, new ObjectMapper(), graphCompletion);
    when(graphCompletion.complete(anyLong(), anyList()))
        .thenReturn(new MetricGraphCompletionService.CompletionResult(1, 0));
    query =
        new MetricQuery(
            "上海银行2024年营业收入是多少",
            List.of("上海银行"),
            List.of(2024),
            List.of("OPERATING_REVENUE"),
            List.of("营业收入"));
  }

  @Test
  void returnsStructuredGraphValueWithoutRecallingVectors() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList()))
        .thenReturn(
            List.of(
                new BankMetricPoint(
                    "上海银行", 2024, "OPERATING_REVENUE", "营业收入", 100.0, "亿元", "证据", "年报")));

    var result = service.recallWhenMissing(1L, query);

    assertTrue(result.handled());
    assertEquals(1, result.evidence().size());
    assertEquals("NEO4J", result.evidence().get(0).source().name());
    assertEquals(
        "STRUCTURED_METRIC_GRAPH", result.evidence().get(0).metadata().get("retrieval_path"));
    assertTrue(result.evidence().get(0).text().contains("100.0亿元"));
    verifyNoInteractions(vectors, extractor);
  }

  @Test
  void extractsMetricFromHighScoreVectorWhenGraphValueIsMissing() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(new VectorRecallMatch("v1", "营业收入为100亿元", "第100页", "上海银行2024年年度报告", 0.91)));
    when(extractor.extract(anyString()))
        .thenReturn(
            """
            [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入",
              "rawValue":"100亿元","numericValue":100,"unit":"亿元","scope":"集团",
              "evidence":"营业收入为100亿元"}]
            """);
    var result = service.recallWhenMissing(1L, query);

    assertTrue(result.handled());
    assertEquals(1, result.evidence().size());
    assertEquals(0.91, result.evidence().get(0).score());
    assertEquals("上海银行2024年年度报告", result.evidence().get(0).documentName());
    assertEquals("COMPLETED", result.evidence().get(0).metadata().get("graph_completion"));
    verify(graphCompletion).complete(eq(1L), anyList());
  }

  @Test
  void doesNotExposeSimilarRawVectorWhenTargetMetricCannotBeExtracted() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(
                new VectorRecallMatch(
                    "v1", "成本收入比为27.66%", "第16页", "上海银行2024年年度报告", 0.91)));
    when(extractor.extract(anyString())).thenReturn("[]");

    var result = service.recallWhenMissing(1L, query);

    assertTrue(result.handled());
    assertTrue(result.evidence().isEmpty());
    verifyNoInteractions(graphCompletion);
  }

  @Test
  void rejectsExtractedValueForAnotherMetric() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(
                new VectorRecallMatch(
                    "v1", "成本收入比为27.66%", "第16页", "上海银行2024年年度报告", 0.91)));
    when(extractor.extract(anyString()))
        .thenReturn(
            """
            [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
              "metricCode":"COST_INCOME_RATIO","metricName":"成本收入比",
              "rawValue":"27.66%","numericValue":27.66,"unit":"%","scope":"银行",
              "evidence":"成本收入比为27.66%"}]
            """);

    var result = service.recallWhenMissing(1L, query);

    assertTrue(result.evidence().isEmpty());
    verifyNoInteractions(graphCompletion);
  }

  @Test
  void exposesConflictCandidateWithReasonButDoesNotWriteGraph() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(
                new VectorRecallMatch(
                    "v1",
                    "指标名称: 营业收入\n标准化数值: 100亿元\n校验状态: CONFLICT\n不确定原因: 表格中存在两个不同口径",
                    "第16页",
                    "上海银行2024年年度报告",
                    0.87)));
    when(extractor.extract(anyString()))
        .thenReturn(
            """
            [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入",
              "rawValue":"100亿元","numericValue":100,"unit":"亿元","scope":"未确认",
              "evidence":"营业收入100亿元","uncertain":true,
              "uncertaintyReason":"表格中存在两个不同口径"}]
            """);

    var result = service.recallWhenMissing(1L, query);

    assertEquals(1, result.evidence().size());
    var evidence = result.evidence().get(0);
    assertEquals("UNCERTAIN", evidence.metadata().get("candidate_status"));
    assertEquals(true, evidence.metadata().get("requires_user_confirmation"));
    assertEquals("NOT_WRITTEN", evidence.metadata().get("graph_completion"));
    assertTrue(evidence.text().contains("召回置信度：0.8700"));
    assertTrue(evidence.text().contains("不确定原因：表格中存在两个不同口径"));
    verifyNoInteractions(graphCompletion);
  }

  @Test
  void writesOnlyHighestScoreCandidateWhenValuesAndUnitsAgree() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(
                new VectorRecallMatch("v1", "营业收入100亿元", "第10页", "年报.pdf", 0.91),
                new VectorRecallMatch("v2", "营业收入100亿元", "第20页", "年报.pdf", 0.94)));
    when(extractor.extract(anyString()))
        .thenReturn(
            """
            [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100亿元",
              "numericValue":100,"unit":"亿元","evidence":"证据1"},
             {"vectorId":"v2","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100亿元",
              "numericValue":100,"unit":"亿元","evidence":"证据2"}]
            """);
    var result = service.recallWhenMissing(1L, query);

    assertEquals("COMPLETED", result.evidence().get(0).metadata().get("graph_completion"));
    verify(graphCompletion)
        .complete(eq(1L), argThat(values -> values.size() == 1 && "v2".equals(values.get(0).vectorId())));
  }

  @Test
  void requiresConfirmationWhenVectorCandidatesDisagreeOnValueOrUnit() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(
                new VectorRecallMatch("v1", "营业收入100亿元", "第10页", "年报.pdf", 0.91),
                new VectorRecallMatch("v2", "营业收入101亿元", "第20页", "年报.pdf", 0.94)));
    when(extractor.extract(anyString()))
        .thenReturn(
            """
            [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100亿元",
              "numericValue":100,"unit":"亿元","evidence":"证据1"},
             {"vectorId":"v2","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"101亿元",
              "numericValue":101,"unit":"亿元","evidence":"证据2"}]
            """);

    var result = service.recallWhenMissing(1L, query);

    assertTrue(result.evidence().stream().allMatch(item -> "UNCERTAIN".equals(item.metadata().get("candidate_status"))));
    assertTrue(result.evidence().get(0).text().contains("数值或单位不一致"));
    verifyNoInteractions(graphCompletion);
  }

  @Test
  void cleansRawValueAndDeduplicatesEquivalentConflictCandidatesPrimary() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(List.of(
            new VectorRecallMatch("v1", "营业收入100亿元", "第10页", "年报.pdf", 0.91),
            new VectorRecallMatch("v2", "营业收入100亿元", "第11页", "年报.pdf", 0.94),
            new VectorRecallMatch("v3", "营业收入101亿元", "第12页", "年报.pdf", 0.92)));
    when(extractor.extract(anyString())).thenReturn(
        """
        [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
          "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100亿元",
          "numericValue":100,"unit":"亿元","scope":"集团","evidence":"证据1"},
         {"vectorId":"v2","bankName":"上海银行","reportYear":2024,
          "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100",
          "numericValue":100,"unit":"亿元","scope":"集团","evidence":"证据2"},
         {"vectorId":"v3","bankName":"上海银行","reportYear":2024,
          "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"101亿元",
          "numericValue":101,"unit":"亿元","scope":"集团","evidence":"证据3"}]
        """);

    var result = service.recallWhenMissing(1L, query);

    assertEquals(2, result.evidence().size());
    assertEquals("100", result.evidence().get(0).metadata().get("raw_value"));
    assertEquals("亿元", result.evidence().get(0).metadata().get("unit"));
    assertTrue(result.evidence().stream()
        .allMatch(item -> !item.metadata().get("raw_value").toString().contains("亿元")));
    verifyNoInteractions(graphCompletion);
  }

  @Test
  void cleansRawValueAndDeduplicatesEquivalentConflictCandidates() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(List.of(
            new VectorRecallMatch("v1", "营业收入100亿元", "第10页", "年报.pdf", 0.91),
            new VectorRecallMatch("v2", "营业收入100亿元", "第11页", "年报.pdf", 0.94),
            new VectorRecallMatch("v3", "营业收入101亿元", "第12页", "年报.pdf", 0.92)));
    when(extractor.extract(anyString())).thenReturn(
        """
        [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
          "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100亿元",
          "numericValue":100,"unit":"亿元","scope":"集团","evidence":"证据1"},
         {"vectorId":"v2","bankName":"上海银行","reportYear":2024,
          "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100",
          "numericValue":100,"unit":"亿元","scope":"集团","evidence":"证据2"},
         {"vectorId":"v3","bankName":"上海银行","reportYear":2024,
          "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"101亿元",
          "numericValue":101,"unit":"亿元","scope":"集团","evidence":"证据3"}]
        """);

    var result = service.recallWhenMissing(1L, query);

    assertEquals(2, result.evidence().size());
    assertEquals("100", result.evidence().get(0).metadata().get("raw_value"));
    assertEquals("亿元", result.evidence().get(0).metadata().get("unit"));
    assertTrue(result.evidence().stream()
        .allMatch(item -> !item.metadata().get("raw_value").toString().contains("亿元")));
    verifyNoInteractions(graphCompletion);
  }

  @Test
  void matchingIndependentCandidatesCanRemoveSingleCandidateUncertainty() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(
                new VectorRecallMatch("v1", "营业收入100亿元", "第10页", "年报.pdf", 0.91),
                new VectorRecallMatch("v2", "营业收入100亿元", "第20页", "年报.pdf", 0.94)));
    when(extractor.extract(anyString()))
        .thenReturn(
            """
            [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100亿元",
              "numericValue":100,"unit":"亿元","evidence":"证据1","uncertain":true},
             {"vectorId":"v2","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"100亿元",
              "numericValue":100,"unit":"亿元","evidence":"证据2"}]
            """);
    var result = service.recallWhenMissing(1L, query);

    assertTrue(result.evidence().stream().allMatch(item -> "CONFIRMED".equals(item.metadata().get("candidate_status"))));
    verify(graphCompletion).complete(eq(1L), anyList());
  }

  @Test
  void treatsEquivalentAmountScalesAsOneValueAndIgnoresUnitlessDuplicates() {
    when(repository.find(anyLong(), anyList(), anyList(), anyList())).thenReturn(List.of());
    when(vectors.search(anyString(), eq(10), eq(0.8)))
        .thenReturn(
            List.of(
                new VectorRecallMatch("v1", "利息净收入934.27亿元", "第10页", "年报.pdf", 0.94),
                new VectorRecallMatch("v2", "单位：百万元，利息净收入93,427", "第20页", "年报.pdf", 0.91),
                new VectorRecallMatch("v3", "利息净收入93,427", "第30页", "年报.pdf", 0.87)));
    when(extractor.extract(anyString()))
        .thenReturn(
            """
            [{"vectorId":"v1","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"934.27亿元",
              "numericValue":934.27,"unit":"元","evidence":"利息净收入934.27亿元"},
             {"vectorId":"v2","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"93,427",
              "numericValue":93427,"unit":"","evidence":"单位：百万元，利息净收入93,427"},
             {"vectorId":"v3","bankName":"上海银行","reportYear":2024,
              "metricCode":"OPERATING_REVENUE","metricName":"营业收入","rawValue":"93,427",
              "numericValue":93427,"unit":"","evidence":"利息净收入93,427","uncertain":true}]
            """);
    when(graphCompletion.complete(anyLong(), anyList()))
        .thenReturn(new MetricGraphCompletionService.CompletionResult(1, 0));

    var result = service.recallWhenMissing(1L, query);

    assertEquals(1, result.evidence().size());
    assertTrue(result.evidence().stream().allMatch(item -> "CONFIRMED".equals(item.metadata().get("candidate_status"))));
    verify(graphCompletion)
        .complete(
            eq(1L),
            argThat(
                values ->
                    values.size() == 1
                        && "v1".equals(values.get(0).vectorId())
                        && "亿元".equals(values.get(0).unit())));
  }
}
