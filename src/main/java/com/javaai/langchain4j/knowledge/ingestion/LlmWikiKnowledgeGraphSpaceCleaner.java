package com.javaai.langchain4j.knowledge.ingestion;

import com.javaai.langchain4j.knowledge.llmwiki.graph.LlmWikiGraphRepository;
import org.springframework.stereotype.Component;

@Component
public class LlmWikiKnowledgeGraphSpaceCleaner implements KnowledgeGraphSpaceCleaner {
  private final LlmWikiGraphRepository graph;
  public LlmWikiKnowledgeGraphSpaceCleaner(LlmWikiGraphRepository graph){this.graph=graph;}
  @Override public String graphSpace(){return "llm-wiki";}
  @Override public void deleteDocument(String documentId){graph.deleteDocument(documentId);}
}
