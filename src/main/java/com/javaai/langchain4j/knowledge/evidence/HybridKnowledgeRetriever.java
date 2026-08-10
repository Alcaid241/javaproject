/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.evidence;

import com.javaai.langchain4j.agent.resilience.CircuitBreakerRegistry;
import com.javaai.langchain4j.knowledge.dto.GraphEvidence;
import com.javaai.langchain4j.knowledge.metric.MetricQuery;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphQueryService;
import com.javaai.langchain4j.knowledge.service.MetricQueryRecallService;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class HybridKnowledgeRetriever {
  private final KnowledgeGraphQueryService graphQueryService;
  private final ContentRetriever vectorRetriever;
  private final CircuitBreakerRegistry circuitBreakers;
  private final MetricQueryRecallService metricRecallService;

  @Autowired
  public HybridKnowledgeRetriever(
      KnowledgeGraphQueryService graphQueryService,
      @Qualifier("bankVectorContentRetriever") ContentRetriever vectorRetriever,
      CircuitBreakerRegistry circuitBreakers,
      MetricQueryRecallService metricRecallService) {
    this.graphQueryService = graphQueryService;
    this.vectorRetriever = vectorRetriever;
    this.circuitBreakers = circuitBreakers;
    this.metricRecallService = metricRecallService;
  }

  /** 保留旧构造器，便于已有的纯检索单元测试继续隔离运行。 */
  public HybridKnowledgeRetriever(
      KnowledgeGraphQueryService graphQueryService,
      ContentRetriever vectorRetriever,
      CircuitBreakerRegistry circuitBreakers) {
    this(graphQueryService, vectorRetriever, circuitBreakers, null);
  }

  public List<KnowledgeEvidence> search(Long userId, String question, int limit) {
    return searchDetailed(userId, question, limit).evidence();
  }

  public RetrievalResult searchDetailed(Long userId, String question, int limit) {
    return searchDetailed(userId, question, limit, null);
  }

  public RetrievalResult searchDetailed(
      Long userId, String question, int limit, MetricQuery metricQuery) {
    if (metricRecallService != null && metricQuery != null && metricQuery.isExact()) {
      var recall = metricRecallService.recallWhenMissing(userId, metricQuery);
      if (recall.handled()) {
        return new RetrievalResult(
            recall.evidence().stream().limit(Math.max(1, limit)).toList(),
            recall.graphFailed(),
            recall.vectorFailed());
      }
    }
    List<KnowledgeEvidence> candidates = new ArrayList<>();
    boolean graphFailed = false;
    boolean vectorFailed = false;
    var graphBreaker = circuitBreakers.forSkill("neo4j.retrieval");
    try {
      if (!graphBreaker.tryAcquirePermission())
        throw new IllegalStateException("Neo4j circuit breaker is open");
      long graphStarted = System.nanoTime();
      List<GraphEvidence> graphResults = graphQueryService.search(userId, question, limit);
      graphBreaker.onSuccess(
          System.nanoTime() - graphStarted, java.util.concurrent.TimeUnit.NANOSECONDS);
      for (GraphEvidence item : graphResults) {
        candidates.add(
            new KnowledgeEvidence(
                id(item.toContextText()),
                EvidenceSource.NEO4J,
                item.documentName(),
                item.toContextText(),
                0.95,
                Map.of("relationType", safe(item.relationType()))));
      }
    } catch (RuntimeException error) {
      graphFailed = true;
      if (error.getMessage() == null || !error.getMessage().contains("circuit breaker is open")) {
        graphBreaker.onError(0, java.util.concurrent.TimeUnit.NANOSECONDS, error);
      }
    }
    // Neo4j is the primary online knowledge source. The uploaded file is only
    // used by the asynchronous ingestion pipeline; vector retrieval is a
    // fallback and must not add latency when graph evidence is already usable.
    if (candidates.isEmpty()) {
      try {
        for (Content content : vectorRetriever.retrieve(Query.from(question))) {
          TextSegment segment = content.textSegment();
          String text = segment.text();
          String vectorId = metadata(segment, "id");
          String source = metadata(segment, "source");
          String documentName = metadata(segment, "document_name");
          candidates.add(
              new KnowledgeEvidence(
                  vectorId.isBlank() ? id(text) : vectorId,
                  EvidenceSource.VECTOR,
                  documentName,
                  text,
                  0.75,
                  Map.of("source", source, "document_name", documentName)));
        }
      } catch (RuntimeException ignored) {
        vectorFailed = true;
      }
    }

    Map<String, KnowledgeEvidence> deduplicated = new LinkedHashMap<>();
    candidates.stream()
        .sorted(Comparator.comparingDouble(KnowledgeEvidence::score).reversed())
        .forEach(item -> deduplicated.putIfAbsent(normalize(item.text()), item));
    return new RetrievalResult(
        deduplicated.values().stream().limit(Math.max(1, limit)).toList(),
        graphFailed,
        vectorFailed);
  }

  private String normalize(String value) {
    return safe(value).toLowerCase(Locale.ROOT).replaceAll("\\s+", "").trim();
  }

  private String id(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(safe(value).getBytes(StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private String safe(String value) {
    return value == null ? "" : value;
  }

  private String metadata(TextSegment segment, String key) {
    if (segment == null || segment.metadata() == null || !segment.metadata().containsKey(key)) {
      return "";
    }
    return safe(segment.metadata().getString(key));
  }

  public record RetrievalResult(
      List<KnowledgeEvidence> evidence, boolean graphFailed, boolean vectorFailed) {}
}
