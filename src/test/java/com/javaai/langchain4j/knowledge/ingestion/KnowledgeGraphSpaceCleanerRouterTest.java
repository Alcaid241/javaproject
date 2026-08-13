package com.javaai.langchain4j.knowledge.ingestion;

import static org.mockito.Mockito.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeGraphSpaceCleanerRouterTest {
  @Test void deletesOnlyFromTaskGraphSpace(){
    KnowledgeGraphSpaceCleaner legacy=mock(KnowledgeGraphSpaceCleaner.class);
    KnowledgeGraphSpaceCleaner wiki=mock(KnowledgeGraphSpaceCleaner.class);
    when(legacy.graphSpace()).thenReturn("legacy"); when(wiki.graphSpace()).thenReturn("llm-wiki");
    new KnowledgeGraphSpaceCleanerRouter(List.of(legacy,wiki)).deleteDocument("llm-wiki","doc-1");
    verify(wiki).deleteDocument("doc-1"); verify(legacy,never()).deleteDocument(anyString());
  }
}
