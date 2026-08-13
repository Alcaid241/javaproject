package com.javaai.langchain4j.knowledge;

import com.javaai.langchain4j.knowledge.entity.KnowledgeDocumentEntity;
import com.javaai.langchain4j.knowledge.mapper.KnowledgeDocumentMapper;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.service.KnowledgeTaskStore;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class KnowledgeDocumentPersistenceTest {
    @Test void persistsRealChunkCounters() {
        KnowledgeDocumentMapper mapper=mock(KnowledgeDocumentMapper.class);
        KnowledgeTaskStore store=new KnowledgeTaskStore(mapper);
        KnowledgeDocumentTask task=new KnowledgeDocumentTask(UUID.randomUUID(),7L,"annual.pdf",
                "application/pdf",100, Path.of("annual.pdf"));
        task.beginExtraction(33,12); task.markCurrentChunk(13);

        store.save(task);

        verify(mapper).insert(argThat((KnowledgeDocumentEntity entity) ->
                entity.getChunks()==33 && entity.getProcessedChunks()==12 && entity.getCurrentChunk()==13
                        && "legacy".equals(entity.getPipelineVersion())
                        && "legacy".equals(entity.getGraphSpace())));
    }

    @Test void sharedDocumentLookupDoesNotFilterByUploader() {
        UUID id=UUID.randomUUID();
        KnowledgeDocumentEntity entity=new KnowledgeDocumentEntity();
        entity.setId(id.toString()); entity.setUserId(7L); entity.setFileName("shared.pdf");
        entity.setContentType("application/pdf"); entity.setFileSize(100L);
        entity.setStoredPath("shared.pdf"); entity.setStatus("COMPLETED");
        entity.setUploadedAt(LocalDateTime.now());
        KnowledgeDocumentMapper mapper=mock(KnowledgeDocumentMapper.class);
        when(mapper.selectById(id.toString())).thenReturn(entity);

        KnowledgeDocumentTask document=new KnowledgeTaskStore(mapper).requireOwned(id,99L);

        assertThat(document.getUserId()).isEqualTo(7L);
        assertThat(document.getPipelineVersion()).isEqualTo("legacy");
        assertThat(document.getGraphSpace()).isEqualTo("legacy");
        verify(mapper).selectById(id.toString());
    }
}
