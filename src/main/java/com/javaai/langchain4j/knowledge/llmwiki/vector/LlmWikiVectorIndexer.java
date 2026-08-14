package com.javaai.langchain4j.knowledge.llmwiki.vector;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractedFact;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Best-effort Pinecone boundary for validated LLM-Wiki facts. */
@Component
public class LlmWikiVectorIndexer {
  private static final Logger log = LoggerFactory.getLogger(LlmWikiVectorIndexer.class);
  private final ObjectProvider<EmbeddingModel> models;
  private final ObjectProvider<EmbeddingStore<TextSegment>> stores;
  private final LlmWikiVectorRecordFactory records;
  private final LlmWikiVectorRecordStore registry;

  public LlmWikiVectorIndexer(
      ObjectProvider<EmbeddingModel> models,
      ObjectProvider<EmbeddingStore<TextSegment>> stores,
      LlmWikiVectorRecordFactory records,
      LlmWikiVectorRecordStore registry) {
    this.models = models;
    this.stores = stores;
    this.records = records;
    this.registry = registry;
  }

  public IndexResult replace(
      KnowledgeDocumentTask task, List<LlmWikiExtractedFact> facts,
      String skillHash, String requirementsHash) {
    try {
      EmbeddingModel model = models.getIfAvailable();
      EmbeddingStore<TextSegment> store = stores.getIfAvailable();
      if (model == null || store == null) return new IndexResult(0, false);
      var unique = new LinkedHashMap<String, LlmWikiVectorRecordFactory.VectorRecord>();
      facts.stream()
          .map(fact -> records.create(task, fact, skillHash, requirementsHash))
          .forEach(record -> unique.put(record.id(), record));
      List<LlmWikiVectorRecordFactory.VectorRecord> prepared = List.copyOf(unique.values());
      List<String> newIds =
          prepared.stream().map(LlmWikiVectorRecordFactory.VectorRecord::id).toList();
      List<TextSegment> segments =
          prepared.stream().map(LlmWikiVectorRecordFactory.VectorRecord::segment).toList();
      if (!segments.isEmpty()) {
        store.addAll(newIds, model.embedAll(segments).content(), segments);
      }
      List<String> obsolete = new ArrayList<>(registry.listIds(task.getId().toString()));
      obsolete.removeAll(new HashSet<>(newIds));
      if (!obsolete.isEmpty()) store.removeAll(obsolete);
      registry.replace(task.getId().toString(), newIds);
      return new IndexResult(newIds.size(), true);
    } catch (Exception error) {
      log.warn("LLM-Wiki向量索引降级: taskId={}, error={}", task.getId(), error.getMessage());
      return new IndexResult(0, false);
    }
  }

  public void deleteDocument(String documentId) {
    List<String> ids = registry.listIds(documentId);
    if (!ids.isEmpty()) {
      EmbeddingStore<TextSegment> store = stores.getIfAvailable();
      if (store == null) throw new IllegalStateException("向量库不可用，无法删除LLM-Wiki文档向量");
      store.removeAll(ids);
    }
    registry.delete(documentId);
  }

  public record IndexResult(int indexed, boolean available) {}
}
