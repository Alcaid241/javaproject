/** 文件职责：按批次把 Neo4j 历史切片重建到新的 Pinecone namespace。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.dto.VectorMigrationResult;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 历史向量迁移编排服务；失败切片不会阻断同批其他切片。 */
@Service
public class KnowledgeVectorMigrationService {

  private static final Logger log = LoggerFactory.getLogger(KnowledgeVectorMigrationService.class);

  private final KnowledgeGraphRepository graphRepository;
  private final KnowledgeSourceExtractor sourceExtractor;
  private final KnowledgeVectorIdGenerator idGenerator;
  private final KnowledgeVectorMigrationWriter writer;
  private final int defaultBatchSize;
  private final String targetNamespace;

  public KnowledgeVectorMigrationService(
      KnowledgeGraphRepository graphRepository,
      KnowledgeSourceExtractor sourceExtractor,
      KnowledgeVectorIdGenerator idGenerator,
      KnowledgeVectorMigrationWriter writer,
      @Value("${knowledge.vector.migration.batch-size:50}") int defaultBatchSize,
      @Value("${knowledge.vector.migration.target-namespace:xiaozhi-namespace-v3}")
          String targetNamespace) {
    this.graphRepository = graphRepository;
    this.sourceExtractor = sourceExtractor;
    this.idGenerator = idGenerator;
    this.writer = writer;
    this.defaultBatchSize = Math.max(1, Math.min(defaultBatchSize, 200));
    this.targetNamespace = targetNamespace;
  }

  public VectorMigrationResult migrateBatch(int offset, int limit) {
    int safeOffset = Math.max(0, offset);
    int safeLimit = Math.max(1, Math.min(limit, 200));
    long total = graphRepository.countVectorMigrationChunks();
    List<KnowledgeGraphRepository.VectorMigrationChunk> chunks =
        graphRepository.listVectorMigrationChunks(safeOffset, safeLimit);
    int succeeded = 0;
    List<String> failures = new ArrayList<>();

    for (KnowledgeGraphRepository.VectorMigrationChunk chunk : chunks) {
      try {
        String id = idGenerator.generate(chunk.documentName(), chunk.chunkId(), chunk.text());
        writer.write(sourceExtractor.extract(id, chunk.text(), chunk.documentName()));
        succeeded++;
      } catch (RuntimeException error) {
        failures.add(chunk.chunkId() + "：" + readable(error));
        log.warn(
            "历史向量迁移失败: chunkId={}, documentName={}, reason={}",
            chunk.chunkId(),
            chunk.documentName(),
            error.getMessage());
      }
    }

    int nextOffset = safeOffset + chunks.size();
    return new VectorMigrationResult(
        total,
        safeOffset,
        chunks.size(),
        succeeded,
        failures.size(),
        nextOffset,
        nextOffset >= total || chunks.isEmpty(),
        targetNamespace,
        failures);
  }

  public VectorMigrationResult migrateAll() {
    long total = graphRepository.countVectorMigrationChunks();
    int offset = 0;
    int scanned = 0;
    int succeeded = 0;
    List<String> failures = new ArrayList<>();

    while (offset < total) {
      VectorMigrationResult batch = migrateBatch(offset, defaultBatchSize);
      scanned += batch.scanned();
      succeeded += batch.succeeded();
      failures.addAll(batch.failures());
      if (batch.scanned() == 0) break;
      offset = batch.nextOffset();
    }

    return new VectorMigrationResult(
        total,
        0,
        scanned,
        succeeded,
        failures.size(),
        offset,
        offset >= total,
        targetNamespace,
        failures);
  }

  private String readable(Throwable error) {
    String message = error.getMessage();
    if (message == null || message.isBlank()) message = error.getClass().getSimpleName();
    return message.length() > 300 ? message.substring(0, 300) : message;
  }
}
