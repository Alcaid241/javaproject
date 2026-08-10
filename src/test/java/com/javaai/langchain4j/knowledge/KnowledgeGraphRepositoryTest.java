package com.javaai.langchain4j.knowledge;

import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.neo4j.core.Neo4jClient;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class KnowledgeGraphRepositoryTest {
    @Test void documentDeletionExecutesGraphAndOrphanCleanupQueries() {
        Neo4jClient client=mock(Neo4jClient.class,RETURNS_DEEP_STUBS);
        new KnowledgeGraphRepository(client).deleteDocument("document-id");
        verify(client,times(5)).query(anyString());
    }
}
