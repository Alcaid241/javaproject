package com.javaai.langchain4j.knowledge.model;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeDocumentTaskProgressTest {
    @Test void reportsRealChunkProgress() {
        KnowledgeDocumentTask task = new KnowledgeDocumentTask(UUID.randomUUID(), 1L,
                "report.pdf", "application/pdf", 10, Path.of("report.pdf"));
        task.beginExtraction(33, 11);
        task.markCurrentChunk(12);
        assertThat(task.getChunks()).isEqualTo(33);
        assertThat(task.getProcessedChunks()).isEqualTo(11);
        assertThat(task.getCurrentChunk()).isEqualTo(12);
        assertThat(task.getProgress()).isEqualTo(41);
    }
}
