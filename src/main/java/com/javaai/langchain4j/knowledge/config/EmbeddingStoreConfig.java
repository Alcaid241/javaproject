/** 文件职责：集中声明对应模块的 Spring Bean 和运行参数。 */
package com.javaai.langchain4j.knowledge.config;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import dev.langchain4j.store.embedding.pinecone.PineconeServerlessIndexConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Primary;

@Configuration
public class EmbeddingStoreConfig {

  @Autowired private EmbeddingModel embeddingModel;

  @Value("${knowledge.vector.pinecone.index:xiaozhi-index}")
  private String indexName;

  @Value("${knowledge.vector.pinecone.api-key:}")
  private String apiKey;

  @Value("${knowledge.vector.pinecone.namespace:xiaozhi-namespace-v3}")
  private String activeNamespace;

  @Value("${knowledge.vector.migration.target-namespace:xiaozhi-namespace-v3}")
  private String migrationNamespace;

  @Bean
  @Lazy
  @Primary
  public EmbeddingStore<TextSegment> embeddingStore() {
    return pineconeStore(activeNamespace);
  }

  /** 仅供历史向量迁移使用；迁移完成前不会替换线上 namespace。 */
  @Bean("vectorMigrationEmbeddingStore")
  @Lazy
  public EmbeddingStore<TextSegment> vectorMigrationEmbeddingStore() {
    return pineconeStore(migrationNamespace);
  }

  private EmbeddingStore<TextSegment> pineconeStore(String namespace) {
    return PineconeEmbeddingStore.builder()
        .apiKey(apiKey)
        .index(indexName)
        .nameSpace(namespace)
        .createIndex(
            PineconeServerlessIndexConfig.builder()
                .cloud("AWS")
                .region("us-east-1")
                .dimension(embeddingModel.dimension())
                .build())
        .build();
  }
}
