package com.javaai.langchain4j.knowledge.ingestion;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;

/** A versioned document-ingestion pipeline. */
public interface KnowledgeIngestionPipeline {
  String id();

  void process(KnowledgeDocumentTask task);
}
