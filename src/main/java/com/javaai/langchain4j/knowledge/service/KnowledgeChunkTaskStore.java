/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.javaai.langchain4j.knowledge.entity.KnowledgeChunkTaskEntity;
import com.javaai.langchain4j.knowledge.mapper.KnowledgeChunkTaskMapper;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

@Component
public class KnowledgeChunkTaskStore {

  private final KnowledgeChunkTaskMapper mapper;

  public KnowledgeChunkTaskStore(KnowledgeChunkTaskMapper mapper) {
    this.mapper = mapper;
  }

  public Set<Integer> completedIndexes(String documentId) {
    return mapper
        .selectList(
            new LambdaQueryWrapper<KnowledgeChunkTaskEntity>()
                .eq(KnowledgeChunkTaskEntity::getDocumentId, documentId)
                .eq(KnowledgeChunkTaskEntity::getStatus, "COMPLETED"))
        .stream()
        .map(KnowledgeChunkTaskEntity::getChunkIndex)
        .collect(Collectors.toSet());
  }

  public void markCompleted(String documentId, int chunkIndex) {
    markCompleted(documentId, chunkIndex, 1, 0L);
  }

  public void markRunning(String documentId, int chunkIndex, int attempt) {
    saveState(documentId, chunkIndex, "RUNNING", attempt, null, null);
  }

  public void markCompleted(String documentId, int chunkIndex, int attempts, long durationMs) {
    saveState(documentId, chunkIndex, "COMPLETED", attempts, durationMs, null);
  }

  public void markFailed(
      String documentId, int chunkIndex, int attempts, long durationMs, String error) {
    saveState(documentId, chunkIndex, "FAILED", attempts, durationMs, error);
  }

  private void saveState(
      String documentId,
      int chunkIndex,
      String status,
      int attempts,
      Long durationMs,
      String error) {
    KnowledgeChunkTaskEntity existing =
        mapper.selectOne(
            new LambdaQueryWrapper<KnowledgeChunkTaskEntity>()
                .eq(KnowledgeChunkTaskEntity::getDocumentId, documentId)
                .eq(KnowledgeChunkTaskEntity::getChunkIndex, chunkIndex));
    if (existing == null) {
      KnowledgeChunkTaskEntity entity = new KnowledgeChunkTaskEntity();
      entity.setDocumentId(documentId);
      entity.setChunkIndex(chunkIndex);
      entity.setStatus(status);
      entity.setAttempts(attempts);
      entity.setDurationMs(durationMs);
      entity.setErrorMessage(error);
      entity.setUpdatedAt(LocalDateTime.now());
      try {
        mapper.insert(entity);
      } catch (DuplicateKeyException ignored) {
        // Another recovery attempt completed the same idempotent chunk.
      }
      return;
    }
    existing.setStatus(status);
    existing.setAttempts(attempts);
    existing.setDurationMs(durationMs);
    existing.setErrorMessage(error);
    existing.setUpdatedAt(LocalDateTime.now());
    mapper.updateById(existing);
  }

  public void deleteForDocument(String documentId) {
    mapper.delete(
        new LambdaQueryWrapper<KnowledgeChunkTaskEntity>()
            .eq(KnowledgeChunkTaskEntity::getDocumentId, documentId));
  }
}
