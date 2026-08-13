package com.javaai.langchain4j.knowledge.visualization;

import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphVisualizationService;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class LegacyGraphVisualizationProvider implements KnowledgeGraphVisualizationProvider {
  private final KnowledgeGraphVisualizationService service;
  public LegacyGraphVisualizationProvider(KnowledgeGraphVisualizationService service) { this.service = service; }
  @Override public String graphSpace() { return "legacy"; }
  @Override public KnowledgeGraphVisualizationResponse getGraph(Long userId, UUID documentId) {
    return service.getGraph(userId, documentId);
  }
}
