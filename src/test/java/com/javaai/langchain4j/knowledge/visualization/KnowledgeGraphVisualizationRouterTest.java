package com.javaai.langchain4j.knowledge.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeGraphVisualizationRouterTest {
  @Test void returnsConfiguredLlmWikiGraphWithoutCallingLegacyProvider(){
    KnowledgeGraphVisualizationProvider legacy=mock(KnowledgeGraphVisualizationProvider.class);
    KnowledgeGraphVisualizationProvider wiki=mock(KnowledgeGraphVisualizationProvider.class);
    when(legacy.graphSpace()).thenReturn("legacy"); when(wiki.graphSpace()).thenReturn("llm-wiki");
    var expected=new KnowledgeGraphVisualizationResponse(List.of(),List.of(),0,0,0);
    when(wiki.getGraph(7L,null)).thenReturn(expected);
    var router=new KnowledgeGraphVisualizationRouter(List.of(legacy,wiki),"llm-wiki");
    assertThat(router.getGraph(7L,null)).isSameAs(expected);
    verifyNoInteractions(legacy);
  }
}
