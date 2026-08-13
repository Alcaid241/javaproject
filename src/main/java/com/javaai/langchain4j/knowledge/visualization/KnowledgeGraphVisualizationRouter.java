package com.javaai.langchain4j.knowledge.visualization;

import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class KnowledgeGraphVisualizationRouter {
  private final Map<String,KnowledgeGraphVisualizationProvider> providers;
  private final String visibleSpace;
  public KnowledgeGraphVisualizationRouter(List<KnowledgeGraphVisualizationProvider> providers,
      @Value("${knowledge.graph.visible-space:llm-wiki}") String visibleSpace) {
    Map<String,KnowledgeGraphVisualizationProvider> indexed=new LinkedHashMap<>();
    providers.forEach(p->{if(indexed.putIfAbsent(p.graphSpace(),p)!=null)throw new IllegalStateException("Duplicate graph visualization provider: "+p.graphSpace());});
    if(!indexed.containsKey(visibleSpace))throw new IllegalStateException("Unknown visible graph space: "+visibleSpace);
    this.providers=Map.copyOf(indexed); this.visibleSpace=visibleSpace;
  }
  public KnowledgeGraphVisualizationResponse getGraph(Long userId,UUID documentId){return providers.get(visibleSpace).getGraph(userId,documentId);}
}
