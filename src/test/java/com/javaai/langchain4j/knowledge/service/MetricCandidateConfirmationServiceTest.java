package com.javaai.langchain4j.knowledge.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.javaai.langchain4j.knowledge.model.PendingMetricCandidate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MetricCandidateConfirmationServiceTest {
  private PendingMetricCandidateStore store;
  private MetricGraphCompletionService completion;
  private MetricCandidateConfirmationService service;
  private PendingMetricCandidate candidate;

  @BeforeEach
  void setUp() {
    store = mock(PendingMetricCandidateStore.class);
    completion = mock(MetricGraphCompletionService.class);
    service =
        new MetricCandidateConfirmationService(
            new MetricCandidateResponseService(), store, completion);
    candidate =
        new PendingMetricCandidate(
            "vector-1", "上海银行", 2024, "NET_PROFIT", "净利润", "225.46亿元", 225.46,
            "亿元", "集团", "净利润225.46亿元", "第100页", "上海银行2024年年度报告", 0.87,
            "合并口径与母公司口径同时出现");
  }

  @Test
  void writesAndConsumesCandidateOnlyAfterExplicitConfirmation() {
    when(store.find(1L, 10L)).thenReturn(List.of(candidate));
    when(completion.completeConfirmedByUser(eq(1L), anyList()))
        .thenReturn(new MetricGraphCompletionService.CompletionResult(1, 0));

    var response = service.confirmIfRequested(1L, 10L, "确认加入第1项");

    assertTrue(response.isPresent());
    assertTrue(response.orElseThrow().contains("知识图谱已更新"));
    verify(completion).completeConfirmedByUser(eq(1L), anyList());
    verify(store).remove(1L, 10L, List.of(0));
  }

  @Test
  void ignoresMessageThatIsNotAnExplicitWriteInstruction() {
    assertTrue(service.isConfirmationRequest("确认加入第1项"));
    assertTrue(service.isConfirmationRequest("确认加入全部"));
    assertTrue(!service.isConfirmationRequest("请确认一下净利润数据"));
    assertTrue(service.confirmIfRequested(1L, 10L, "请确认一下净利润数据").isEmpty());
    verifyNoInteractions(store, completion);
  }

  @Test
  void keepsCandidateWhenGraphWriteIsNotVerified() {
    when(store.find(1L, 10L)).thenReturn(List.of(candidate));
    when(completion.completeConfirmedByUser(eq(1L), anyList()))
        .thenReturn(new MetricGraphCompletionService.CompletionResult(0, 1));

    String response = service.confirmIfRequested(1L, 10L, "确认加入第1项").orElseThrow();

    assertTrue(response.contains("写入未完成"));
    verify(store, never()).remove(anyLong(), anyLong(), anyList());
  }

  @Test
  void rejectsCandidateIndexOutsideCurrentPendingList() {
    when(store.find(1L, 10L)).thenReturn(List.of(candidate));

    String response = service.confirmIfRequested(1L, 10L, "确认加入第2项").orElseThrow();

    assertTrue(response.contains("候选序号无效"));
    verifyNoInteractions(completion);
  }

  @Test
  void writesMultipleSelectedCandidatesInOneInstruction() {
    when(store.find(1L, 10L)).thenReturn(List.of(candidate, candidate, candidate));
    when(completion.completeConfirmedByUser(eq(1L), anyList()))
        .thenReturn(new MetricGraphCompletionService.CompletionResult(3, 0));

    String response =
        service.confirmIfRequested(1L, 10L, "确认加入第1、2、3项").orElseThrow();

    assertTrue(response.contains("已加入 3 项"));
    verify(completion).completeConfirmedByUser(eq(1L), argThat(values -> values.size() == 3));
    verify(store).remove(1L, 10L, List.of(0, 1, 2));
  }

  @Test
  void decliningCandidatesClearsPendingStateWithoutWriting() {
    when(store.find(1L, 10L)).thenReturn(List.of(candidate));

    String response = service.confirmIfRequested(1L, 10L, "暂不写入").orElseThrow();

    assertTrue(response.contains("不会加入知识图谱"));
    verify(store).clear(1L, 10L);
    verifyNoInteractions(completion);
  }

  @Test
  void recognizesDeclineAliasesAsCandidateCommands() {
    assertTrue(service.isConfirmationRequest("不写入"));
    assertTrue(service.isConfirmationRequest("不加入"));
    assertTrue(service.isConfirmationRequest("这些候选不写入知识图谱"));
    assertTrue(service.isConfirmationRequest("这些候选不加入知识图谱"));
    assertFalse(service.isConfirmationRequest("别加入知识图谱"));
    assertTrue(!service.isConfirmationRequest("取消写入知识图谱"));
  }

  @Test
  void doesNotTreatMetricNamesContainingBuAsDeclineCommands() {
    assertFalse(service.isConfirmationRequest("平安银行24年不良贷款率"));
    assertTrue(service.confirmIfRequested(1L, 10L, "平安银行24年不良贷款率").isEmpty());
    verifyNoInteractions(store, completion);
  }

  @Test
  void recognizesChineseCandidateNumbersAfterConfirmationKeyword() {
    when(store.find(1L, 10L)).thenReturn(List.of(candidate, candidate, candidate));
    when(completion.completeConfirmedByUser(eq(1L), anyList()))
        .thenReturn(new MetricGraphCompletionService.CompletionResult(3, 0));

    service.confirmIfRequested(1L, 10L, "好的，确认加入第一、二、三项，谢谢").orElseThrow();

    verify(store).remove(1L, 10L, List.of(0, 1, 2));
  }

  @Test
  void declineKeywordsTakePriorityOverConfirmation() {
    when(store.find(1L, 10L)).thenReturn(List.of(candidate));

    service.confirmIfRequested(1L, 10L, "确认加入第1项，但不写入").orElseThrow();

    verify(store).clear(1L, 10L);
    verifyNoInteractions(completion);
    assertFalse(service.isConfirmationRequest("别写入"));
  }
}
