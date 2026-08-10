/** 文件职责：把历史知识切片写入迁移目标 Pinecone namespace。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.KnowledgeVectorSegment;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** 使用指定向量 ID 写入迁移 namespace，重复执行时保持幂等。 */
@Component
public class KnowledgeVectorMigrationWriter {

  private final EmbeddingModel embeddingModel;
  private final EmbeddingStore<TextSegment> migrationStore;
  private final KnowledgeVectorRecordFactory records;

  public KnowledgeVectorMigrationWriter(
      EmbeddingModel embeddingModel,
      @Qualifier("vectorMigrationEmbeddingStore") EmbeddingStore<TextSegment> migrationStore,
      KnowledgeVectorRecordFactory records) {
    this.embeddingModel = embeddingModel;
    this.migrationStore = migrationStore;
    this.records = records;
  }

  public void write(KnowledgeVectorSegment segment) {
    TextSegment record = records.create(segment);
    migrationStore.addAll(
        List.of(segment.id()), List.of(embeddingModel.embed(record).content()), List.of(record));
  }
}
