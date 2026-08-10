package com.javaai.langchain4j.knowledge.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.model.RecalledMetricValue;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MetricGraphCompletionServiceTest {
  @Test
  void writesHighScoreMetricUsingStableIdentifiers() {
    KnowledgeGraphRepository repository = mock(KnowledgeGraphRepository.class);
    MetricGraphCompletionService service =
        new MetricGraphCompletionService(repository, new MetricDictionary(new ObjectMapper()));
    when(repository.findDocumentId(1L, "上海银行2024年年度报告"))
        .thenReturn(Optional.of("existing-document"));
    when(repository.metricValueExists(anyString())).thenReturn(true);
    RecalledMetricValue value =
        new RecalledMetricValue(
            "vector-1",
            "上海银行",
            2024,
            "OPERATING_REVENUE",
            "营业收入",
            "100亿元",
            100D,
            "亿元",
            "集团",
            "营业收入为100亿元",
            "第100页",
            "上海银行2024年年度报告",
            0.91);

    var first = service.complete(1L, List.of(value));
    var second = service.complete(1L, List.of(value));

    assertEquals(1, first.written());
    assertEquals(1, second.written());
    verify(repository, times(2))
        .mergeRecalledBankMetric(
            eq("existing-document"),
            anyString(),
            anyString(),
            anyString(),
            argThat(
                stored ->
                    "100亿元".equals(stored.rawValue())
                        && stored.numericValue().equals(10000D)
                        && "百万元".equals(stored.unit())),
            any(),
            eq(1L));
  }

  @Test
  void writesUserConfirmedCandidateWithConfirmedAuditStatus() {
    KnowledgeGraphRepository repository = mock(KnowledgeGraphRepository.class);
    MetricGraphCompletionService service =
        new MetricGraphCompletionService(repository, new MetricDictionary(new ObjectMapper()));
    when(repository.findDocumentId(1L, "上海银行2024年年度报告"))
        .thenReturn(Optional.of("existing-document"));
    when(repository.metricValueExists(anyString())).thenReturn(true);
    RecalledMetricValue value =
        new RecalledMetricValue(
            "vector-1", "上海银行", 2024, "NET_PROFIT", "净利润", "225.46亿元", 225.46,
            "亿元", "集团", "净利润225.46亿元", "第100页", "上海银行2024年年度报告", 0.87);

    var result = service.completeConfirmedByUser(1L, List.of(value));

    assertEquals(1, result.written());
    verify(repository)
        .mergeUserConfirmedBankMetric(
            eq("existing-document"),
            anyString(),
            anyString(),
            anyString(),
            argThat(
                stored ->
                    "225.46亿元".equals(stored.rawValue())
                        && stored.numericValue().equals(22546D)
                        && "百万元".equals(stored.unit())),
            any(),
            eq(1L));
    verify(repository).metricValueExists(anyString());
  }

  @Test
  void derivesStoredAmountFromRawDisclosureInsteadOfAlreadyScaledNumericValue() {
    KnowledgeGraphRepository repository = mock(KnowledgeGraphRepository.class);
    MetricGraphCompletionService service =
        new MetricGraphCompletionService(repository, new MetricDictionary(new ObjectMapper()));
    when(repository.findDocumentId(1L, "平安银行：2024年年度报告.pdf"))
        .thenReturn(Optional.of("existing-document"));
    when(repository.metricValueExists(anyString())).thenReturn(true);
    RecalledMetricValue value =
        new RecalledMetricValue(
            "vector-1", "平安银行", 2024, "NET_PROFIT", "净利润", "4,948.42 亿元",
            49484200000000D, "百万元", "集团", "证据", "第100页",
            "平安银行：2024年年度报告.pdf", 0.9);

    service.completeConfirmedByUser(1L, List.of(value));

    verify(repository)
        .mergeUserConfirmedBankMetric(
            eq("existing-document"), anyString(), anyString(), anyString(),
            argThat(stored -> stored.numericValue().equals(494842D)
                && "百万元".equals(stored.unit())), any(), eq(1L));
  }

  @Test
  void skipsMetricBelowRequiredVectorScore() {
    KnowledgeGraphRepository repository = mock(KnowledgeGraphRepository.class);
    MetricGraphCompletionService service =
        new MetricGraphCompletionService(repository, new MetricDictionary(new ObjectMapper()));
    RecalledMetricValue value =
        new RecalledMetricValue(
            "vector-1",
            "上海银行",
            2024,
            "OPERATING_REVENUE",
            "营业收入",
            "100亿元",
            100D,
            "亿元",
            "集团",
            "证据",
            "第100页",
            "上海银行2024年年度报告",
            0.79);

    var result = service.complete(1L, List.of(value));

    assertEquals(0, result.written());
    assertEquals(1, result.skipped());
    verifyNoInteractions(repository);
  }

  @Test
  void keepsPercentageUnchangedWhenWritingGraph() {
    KnowledgeGraphRepository repository = mock(KnowledgeGraphRepository.class);
    MetricGraphCompletionService service =
        new MetricGraphCompletionService(repository, new MetricDictionary(new ObjectMapper()));
    when(repository.findDocumentId(1L, "平安银行2024年年度报告"))
        .thenReturn(Optional.of("existing-document"));
    when(repository.metricValueExists(anyString())).thenReturn(true);
    RecalledMetricValue value =
        new RecalledMetricValue(
            "vector-1", "平安银行", 2024, "NPL_RATIO", "不良贷款率", "1.06%", 1.06,
            "%", "集团", "不良贷款率为1.06%", "第100页", "平安银行2024年年度报告", 0.91);

    service.completeConfirmedByUser(1L, List.of(value));

    verify(repository)
        .mergeUserConfirmedBankMetric(
            eq("existing-document"),
            anyString(),
            anyString(),
            anyString(),
            argThat(stored -> stored.numericValue().equals(1.06) && "%".equals(stored.unit())),
            any(),
            eq(1L));
  }
}
