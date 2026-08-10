/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.KnowledgeVectorSegment;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Vector write boundary; graph ingestion remains available if the vector backend is degraded. */
@Component
public class KnowledgeVectorIndexer {
  private static final Logger log = LoggerFactory.getLogger(KnowledgeVectorIndexer.class);
  private final ObjectProvider<EmbeddingModel> models;
  private final ObjectProvider<EmbeddingStore<TextSegment>> stores;
  private final KnowledgeVectorRecordFactory records;

  public KnowledgeVectorIndexer(
      ObjectProvider<EmbeddingModel> models,
      ObjectProvider<EmbeddingStore<TextSegment>> stores,
      KnowledgeVectorRecordFactory records) {
    this.models = models;
    this.stores = stores;
    this.records = records;
  }

  /** 将规范化切片及其来源信息写入向量库。 */
  public boolean index(KnowledgeVectorSegment segment) {
    try {
      EmbeddingModel model = models.getIfAvailable();
      EmbeddingStore<TextSegment> store = stores.getIfAvailable();
      if (model == null || store == null) return false;
      TextSegment indexedSegment = records.create(segment);
      store.addAll(
          List.of(segment.id()),
          List.of(model.embed(indexedSegment).content()),
          List.of(indexedSegment));
      return true;
    } catch (Exception error) {
      log.warn("Vector indexing degraded for id={}: {}", segment.id(), error.getMessage());
      return false;
    }
  }
}
