package com.javaai.langchain4j.knowledge.ingestion;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphIngestionProcessor;
import org.springframework.stereotype.Component;

/** Thin adapter that preserves the original ingestion processor unchanged. */
@Component
public class LegacyKnowledgeIngestionPipeline implements KnowledgeIngestionPipeline {
  public static final String ID = "legacy";
  private final KnowledgeGraphIngestionProcessor processor;

  public LegacyKnowledgeIngestionPipeline(KnowledgeGraphIngestionProcessor processor) {
    this.processor = processor;
  }

  @Override
  public String id() {
    return ID;
  }

  @Override
  public void process(KnowledgeDocumentTask task) {
    processor.process(task);
  }
}
