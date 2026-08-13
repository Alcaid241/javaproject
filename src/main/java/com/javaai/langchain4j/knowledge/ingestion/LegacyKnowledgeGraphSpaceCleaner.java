package com.javaai.langchain4j.knowledge.ingestion;

import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import org.springframework.stereotype.Component;

@Component
public class LegacyKnowledgeGraphSpaceCleaner implements KnowledgeGraphSpaceCleaner {
  private final KnowledgeGraphRepository graph;
  public LegacyKnowledgeGraphSpaceCleaner(KnowledgeGraphRepository graph){this.graph=graph;}
  @Override public String graphSpace(){return "legacy";}
  @Override public void deleteDocument(String documentId){graph.deleteDocument(documentId);}
}
