package com.javaai.langchain4j.knowledge.ingestion;

import com.javaai.langchain4j.knowledge.llmwiki.graph.LlmWikiGraphRepository;
import com.javaai.langchain4j.knowledge.llmwiki.vector.LlmWikiVectorIndexer;
import org.springframework.stereotype.Component;

@Component
public class LlmWikiKnowledgeGraphSpaceCleaner implements KnowledgeGraphSpaceCleaner {
  private final LlmWikiGraphRepository graph;
  private final LlmWikiVectorIndexer vectors;

  public LlmWikiKnowledgeGraphSpaceCleaner(
      LlmWikiGraphRepository graph, LlmWikiVectorIndexer vectors) {
    this.graph = graph;
    this.vectors = vectors;
  }

  @Override
  public String graphSpace() {
    return "llm-wiki";
  }

  @Override
  public void deleteDocument(String documentId) {
    vectors.deleteDocument(documentId);
    graph.deleteDocument(documentId);
  }
}
