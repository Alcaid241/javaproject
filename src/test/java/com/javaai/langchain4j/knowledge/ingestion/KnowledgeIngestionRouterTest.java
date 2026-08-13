package com.javaai.langchain4j.knowledge.ingestion;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class KnowledgeIngestionRouterTest {
  @Test
  void routesByVersionPersistedOnTask() {
    KnowledgeIngestionPipeline legacy = mock(KnowledgeIngestionPipeline.class);
    org.mockito.Mockito.when(legacy.id()).thenReturn("legacy");
    KnowledgeIngestionPipeline newer = mock(KnowledgeIngestionPipeline.class);
    org.mockito.Mockito.when(newer.id()).thenReturn("llm-wiki");
    KnowledgeIngestionRouter router = new KnowledgeIngestionRouter(List.of(legacy, newer), "llm-wiki");
    KnowledgeDocumentTask task = new KnowledgeDocumentTask(
        UUID.randomUUID(), 7L, "report.pdf", "application/pdf", 1, Path.of("report.pdf"),
        "legacy", "legacy");

    router.process(task);

    verify(legacy).process(task);
  }

  @Test
  void failsFastWhenConfiguredPipelineIsUnavailable() {
    KnowledgeIngestionPipeline legacy = mock(KnowledgeIngestionPipeline.class);
    org.mockito.Mockito.when(legacy.id()).thenReturn("legacy");

    assertThatThrownBy(() -> new KnowledgeIngestionRouter(List.of(legacy), "llm-wiki"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("llm-wiki");
  }
}
