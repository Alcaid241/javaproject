package com.javaai.langchain4j.knowledge.visualization;

import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import java.util.UUID;

public interface KnowledgeGraphVisualizationProvider {
  String graphSpace();
  KnowledgeGraphVisualizationResponse getGraph(Long userId, UUID documentId);
}
