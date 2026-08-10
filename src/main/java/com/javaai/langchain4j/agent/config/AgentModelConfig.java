/** 文件职责：集中声明对应模块的 Spring Bean 和运行参数。 */
package com.javaai.langchain4j.agent.config;

import com.javaai.langchain4j.memory.store.RedisBackedChatMemoryStore;
import com.javaai.langchain4j.knowledge.retriever.Neo4jKnowledgeContentRetriever;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentModelConfig {

  private static final Logger log = LoggerFactory.getLogger(AgentModelConfig.class);

  @Autowired private RedisBackedChatMemoryStore redisChatMemoryStore;

  @Bean
  public ChatMemoryProvider bankChatMemoryProvider() {

    return memoryId ->
        MessageWindowChatMemory.builder()
            .id(memoryId)
            .maxMessages(200)
            .chatMemoryStore(redisChatMemoryStore)
            .build();
  }

  @Bean
  ContentRetriever bankVectorContentRetriever(
      ObjectProvider<EmbeddingModel> embeddingModelProvider,
      ObjectProvider<EmbeddingStore<TextSegment>> embeddingStoreProvider) {
    // 向量能力仅作为 Neo4j 无结果时的降级路径。延迟取得模型和存储，
    // 避免启动阶段因外部 Embedding/Pinecone 服务欠费或不可用而拖垮整个应用。
    return query ->
        EmbeddingStoreContentRetriever.builder()
            .embeddingModel(embeddingModelProvider.getObject())
            .embeddingStore(embeddingStoreProvider.getObject())
            .maxResults(1)
            .minScore(0.8)
            .build()
            .retrieve(query);
  }

  @Bean
  ContentRetriever bankHybridContentRetriever(
      @Qualifier("bankVectorContentRetriever") ContentRetriever pineconeRetriever,
      Neo4jKnowledgeContentRetriever neo4jRetriever) {
    return query -> {
      Map<String, dev.langchain4j.rag.content.Content> uniqueContent = new LinkedHashMap<>();

      for (dev.langchain4j.rag.content.Content content : neo4jRetriever.retrieve(query)) {
        uniqueContent.put(content.textSegment().text(), content);
      }

      if (uniqueContent.isEmpty()) {
        try {
          for (dev.langchain4j.rag.content.Content content : pineconeRetriever.retrieve(query)) {
            uniqueContent.putIfAbsent(content.textSegment().text(), content);
          }
        } catch (Exception exception) {
          log.warn("向量降级检索不可用，继续返回Neo4j结果: {}", exception.getMessage());
        }
      }

      return new ArrayList<>(uniqueContent.values());
    };
  }
}
