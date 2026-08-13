package com.javaai.langchain4j.knowledge;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.ingestion.*;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import com.javaai.langchain4j.knowledge.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class KnowledgeDocumentDeleteTest {
    @TempDir Path temp;
    @Test void removesFileChunksAndGraphData() throws Exception {
        UUID id=UUID.randomUUID(); Path file=Files.writeString(temp.resolve("report.pdf"),"data");
        KnowledgeDocumentTask task=new KnowledgeDocumentTask(id,7L,"report.pdf","application/pdf",4,file);
        KnowledgeTaskStore tasks=mock(KnowledgeTaskStore.class);
        KnowledgeChunkTaskStore chunks=mock(KnowledgeChunkTaskStore.class);
        KnowledgeGraphRepository graph=mock(KnowledgeGraphRepository.class);
        KnowledgeGraphSpaceCleanerRouter graphCleaner=mock(KnowledgeGraphSpaceCleanerRouter.class);
        when(tasks.find(id)).thenReturn(Optional.of(task));
        new KnowledgeDocumentDeletionService(tasks,chunks,graphCleaner,new KnowledgeTaskCoordinator()).cleanup(id);
        verify(graphCleaner).deleteDocument("legacy",id.toString()); verify(chunks).deleteForDocument(id.toString()); verify(tasks).remove(id);
        assertThat(file).doesNotExist();
    }

    @Test void deleteRequestUsesMysqlTaskWithoutPreloadingNeo4j() throws Exception {
        UUID id=UUID.randomUUID();
        Path file=Files.writeString(temp.resolve("owned.pdf"),"data");
        KnowledgeDocumentTask task=new KnowledgeDocumentTask(id,7L,"owned.pdf","application/pdf",4,file);
        KnowledgeTaskStore tasks=mock(KnowledgeTaskStore.class);
        KnowledgeGraphIngestionProcessor processor=mock(KnowledgeGraphIngestionProcessor.class);
        KnowledgeIngestionRouter router=new KnowledgeIngestionRouter(
                List.of(new LegacyKnowledgeIngestionPipeline(processor)), "legacy");
        KnowledgeGraphRepository graph=mock(KnowledgeGraphRepository.class);
        KnowledgeGraphSpaceCleanerRouter graphCleaner=mock(KnowledgeGraphSpaceCleanerRouter.class);
        KnowledgeTaskCoordinator coordinator=new KnowledgeTaskCoordinator();
        KnowledgeDocumentDeletionService deletion=mock(KnowledgeDocumentDeletionService.class);
        KnowledgeChunkTaskStore chunks=mock(KnowledgeChunkTaskStore.class);
        when(tasks.require(id)).thenReturn(task);
        KnowledgeDocumentService service=new KnowledgeDocumentService(tasks,router,graph,graphCleaner,
                coordinator,deletion,chunks,temp.toString(),30_000_000);

        // 文档属于共享知识库，其他已认证用户也能执行管理操作。
        service.delete(id,99L);

        verify(graph,never()).listDocuments(anyLong());
        verify(deletion).cleanup(id);
        verify(tasks).save(task);
        verify(tasks).require(id);
    }
}
