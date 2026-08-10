package com.javaai.langchain4j.knowledge.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.javaai.langchain4j.knowledge.model.KnowledgeVectorSegment;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KnowledgeVectorMigrationServiceTest {

  @Test
  void migratesBatchWithStableIdAndSeparatedSource() {
    KnowledgeGraphRepository repository = mock(KnowledgeGraphRepository.class);
    KnowledgeVectorMigrationWriter writer = mock(KnowledgeVectorMigrationWriter.class);
    when(repository.countVectorMigrationChunks()).thenReturn(1L);
    when(repository.listVectorMigrationChunks(0, 50))
        .thenReturn(
            List.of(
                new KnowledgeGraphRepository.VectorMigrationChunk(
                    "上海银行2024年年度报告", "document-1:0", "营业收入为531.12亿元。 来源：年度报告第42页")));
    KnowledgeVectorMigrationService service = service(repository, writer);

    var result = service.migrateBatch(0, 50);

    assertThat(result.scanned()).isEqualTo(1);
    assertThat(result.succeeded()).isEqualTo(1);
    assertThat(result.failed()).isZero();
    assertThat(result.complete()).isTrue();
    assertThat(result.targetNamespace()).isEqualTo("xiaozhi-namespace-v3");
    ArgumentCaptor<KnowledgeVectorSegment> captor =
        ArgumentCaptor.forClass(KnowledgeVectorSegment.class);
    verify(writer).write(captor.capture());
    assertThat(captor.getValue().id()).hasSize(64);
    assertThat(captor.getValue().text()).isEqualTo("营业收入为531.12亿元。");
    assertThat(captor.getValue().source()).isEqualTo("年度报告第42页");
    assertThat(captor.getValue().documentName()).isEqualTo("上海银行2024年年度报告");
  }

  @Test
  void recordsFailedChunkAndContinuesBatch() {
    KnowledgeGraphRepository repository = mock(KnowledgeGraphRepository.class);
    KnowledgeVectorMigrationWriter writer = mock(KnowledgeVectorMigrationWriter.class);
    when(repository.countVectorMigrationChunks()).thenReturn(2L);
    when(repository.listVectorMigrationChunks(0, 50))
        .thenReturn(
            List.of(
                new KnowledgeGraphRepository.VectorMigrationChunk("文档A", "chunk-1", "正文一"),
                new KnowledgeGraphRepository.VectorMigrationChunk("文档A", "chunk-2", "正文二")));
    doThrow(new IllegalStateException("Pinecone unavailable"))
        .doNothing()
        .when(writer)
        .write(any());

    var result = service(repository, writer).migrateBatch(0, 50);

    assertThat(result.scanned()).isEqualTo(2);
    assertThat(result.succeeded()).isEqualTo(1);
    assertThat(result.failed()).isEqualTo(1);
    assertThat(result.failures()).singleElement().asString().contains("chunk-1");
  }

  private KnowledgeVectorMigrationService service(
      KnowledgeGraphRepository repository, KnowledgeVectorMigrationWriter writer) {
    return new KnowledgeVectorMigrationService(
        repository,
        new KnowledgeSourceExtractor(),
        new KnowledgeVectorIdGenerator(),
        writer,
        50,
        "xiaozhi-namespace-v3");
  }
}
