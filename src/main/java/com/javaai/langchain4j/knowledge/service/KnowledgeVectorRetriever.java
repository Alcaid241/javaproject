/** 文件职责：直接查询向量库并保留 Pinecone 返回的真实相似度。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.VectorRecallMatch;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeVectorRetriever {
  private final EmbeddingModel embeddingModel;
  private final EmbeddingStore<TextSegment> embeddingStore;

  public KnowledgeVectorRetriever(
      EmbeddingModel embeddingModel, EmbeddingStore<TextSegment> embeddingStore) {
    this.embeddingModel = embeddingModel;
    this.embeddingStore = embeddingStore;
  }

  public List<VectorRecallMatch> search(String query, int maxResults, double minScore) {
    var request =
        EmbeddingSearchRequest.builder()
            .queryEmbedding(embeddingModel.embed(query).content())
            .maxResults(Math.min(10, Math.max(1, maxResults)))
            .minScore(Math.max(0.8, minScore))
            .build();
    return embeddingStore.search(request).matches().stream()
        .filter(match -> match.embedded() != null && match.score() != null && match.score() >= 0.8)
        .map(
            match -> {
              TextSegment segment = match.embedded();
              String id = metadata(segment, "id");
              return new VectorRecallMatch(
                  id.isBlank() ? safe(match.embeddingId()) : id,
                  segment.text(),
                  metadata(segment, "source"),
                  metadata(segment, "document_name"),
                  match.score());
            })
        .toList();
  }

  private static String metadata(TextSegment segment, String key) {
    if (segment.metadata() == null || !segment.metadata().containsKey(key)) return "";
    return safe(segment.metadata().getString(key));
  }

  private static String safe(String value) {
    return value == null ? "" : value;
  }
}
