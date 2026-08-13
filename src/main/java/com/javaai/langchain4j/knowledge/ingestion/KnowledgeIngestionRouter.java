package com.javaai.langchain4j.knowledge.ingestion;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Selects a pipeline for new tasks and preserves the pipeline recorded on recovered tasks. */
@Component
public class KnowledgeIngestionRouter {
  private final Map<String, KnowledgeIngestionPipeline> pipelines;
  private final String activePipelineId;

  public KnowledgeIngestionRouter(
      List<KnowledgeIngestionPipeline> pipelines,
      @Value("${knowledge.ingestion.pipeline:legacy}") String activePipelineId) {
    Map<String, KnowledgeIngestionPipeline> indexed = new LinkedHashMap<>();
    for (KnowledgeIngestionPipeline pipeline : pipelines) {
      if (indexed.putIfAbsent(pipeline.id(), pipeline) != null) {
        throw new IllegalStateException("Duplicate knowledge ingestion pipeline: " + pipeline.id());
      }
    }
    if (!indexed.containsKey(activePipelineId)) {
      throw new IllegalStateException(
          "Unknown knowledge ingestion pipeline '" + activePipelineId + "'; available: " + indexed.keySet());
    }
    this.pipelines = Map.copyOf(indexed);
    this.activePipelineId = activePipelineId;
  }

  public String activePipelineId() {
    return activePipelineId;
  }

  public void process(KnowledgeDocumentTask task) {
    KnowledgeIngestionPipeline pipeline = pipelines.get(task.getPipelineVersion());
    if (pipeline == null) {
      throw new IllegalStateException(
          "Knowledge task references unavailable pipeline '" + task.getPipelineVersion() + "'");
    }
    pipeline.process(task);
  }
}
