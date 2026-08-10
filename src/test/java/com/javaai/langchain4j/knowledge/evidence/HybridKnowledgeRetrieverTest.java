package com.javaai.langchain4j.knowledge.evidence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.javaai.langchain4j.agent.resilience.CircuitBreakerRegistry;
import com.javaai.langchain4j.knowledge.dto.GraphEvidence;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphQueryService;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import java.util.List;
import org.junit.jupiter.api.Test;

class HybridKnowledgeRetrieverTest {
  @Test
  void usesGraphEvidenceWithoutCallingSlowerVectorRetriever() {
    KnowledgeGraphQueryService graph = mock(KnowledgeGraphQueryService.class);
    ContentRetriever vector = mock(ContentRetriever.class);
    when(graph.search(7L, "问题", 5))
        .thenReturn(
            List.of(new GraphEvidence("银行", "BANK", null, null, null, "证据", "年报.pdf", "图谱原文")));
    when(vector.retrieve(any())).thenReturn(List.of(Content.from(TextSegment.from("向量原文"))));

    List<KnowledgeEvidence> result =
        new HybridKnowledgeRetriever(graph, vector, new CircuitBreakerRegistry())
            .search(7L, "问题", 5);

    assertThat(result).extracting(KnowledgeEvidence::source).containsExactly(EvidenceSource.NEO4J);
    verifyNoInteractions(vector);
  }

  @Test
  void reportsGraphFailureWhileKeepingVectorFallback() {
    KnowledgeGraphQueryService graph = mock(KnowledgeGraphQueryService.class);
    ContentRetriever vector = mock(ContentRetriever.class);
    when(graph.search(7L, "问题", 5)).thenThrow(new IllegalStateException("Neo4j unavailable"));
    when(vector.retrieve(any())).thenReturn(List.of(Content.from(TextSegment.from("降级证据"))));

    var result =
        new HybridKnowledgeRetriever(graph, vector, new CircuitBreakerRegistry())
            .searchDetailed(7L, "问题", 5);

    assertThat(result.graphFailed()).isTrue();
    assertThat(result.evidence()).hasSize(1);
    assertThat(result.evidence().get(0).source()).isEqualTo(EvidenceSource.VECTOR);
  }

  @Test
  void keepsVectorIdSourceAndDocumentNameFromSegmentMetadata() {
    KnowledgeGraphQueryService graph = mock(KnowledgeGraphQueryService.class);
    ContentRetriever vector = mock(ContentRetriever.class);
    Metadata metadata =
        Metadata.from(
            java.util.Map.of(
                "id", "vector-42",
                "source", "年度报告第42页",
                "document_name", "上海银行2024年年度报告"));
    when(graph.search(7L, "营业收入", 5)).thenReturn(List.of());
    when(vector.retrieve(any()))
        .thenReturn(List.of(Content.from(TextSegment.from("营业收入为531.12亿元。", metadata))));

    var result =
        new HybridKnowledgeRetriever(graph, vector, new CircuitBreakerRegistry())
            .searchDetailed(7L, "营业收入", 5);

    assertThat(result.evidence()).hasSize(1);
    KnowledgeEvidence evidence = result.evidence().get(0);
    assertThat(evidence.id()).isEqualTo("vector-42");
    assertThat(evidence.documentName()).isEqualTo("上海银行2024年年度报告");
    assertThat(evidence.metadata())
        .containsEntry("source", "年度报告第42页")
        .containsEntry("document_name", "上海银行2024年年度报告");
  }
}
