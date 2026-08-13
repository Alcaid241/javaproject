package com.javaai.langchain4j.knowledge.ingestion;

public interface KnowledgeGraphSpaceCleaner {
  String graphSpace();
  void deleteDocument(String documentId);
}
