/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.knowledge.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.javaai.langchain4j.knowledge.entity.KnowledgeDocumentEntity;
import com.javaai.langchain4j.knowledge.mapper.KnowledgeDocumentMapper;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentStatus;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class KnowledgeTaskStore {

  private final KnowledgeDocumentMapper mapper;

  public KnowledgeTaskStore(KnowledgeDocumentMapper mapper) {
    this.mapper = mapper;
  }

  @Transactional(transactionManager = "transactionManager")
  public void save(KnowledgeDocumentTask task) {
    KnowledgeDocumentEntity entity = toEntity(task);
    if (mapper.selectById(entity.getId()) == null) {
      mapper.insert(entity);
    } else {
      mapper.updateById(entity);
    }
  }

  public KnowledgeDocumentTask requireOwned(UUID id, Long userId) {
    return require(id);
  }

  /** 知识库为全局共享；userId 仅作为上传者审计字段，不参与访问控制。 */
  public KnowledgeDocumentTask require(UUID id) {
    KnowledgeDocumentEntity entity = mapper.selectById(id.toString());
    if (entity == null) {
      throw new IllegalArgumentException("知识库文档不存在");
    }
    return toTask(entity);
  }

  public Optional<KnowledgeDocumentTask> find(UUID id) {
    return Optional.ofNullable(mapper.selectById(id.toString())).map(this::toTask);
  }

  public List<KnowledgeDocumentTask> listByStatuses(Collection<KnowledgeDocumentStatus> statuses) {
    if (statuses == null || statuses.isEmpty()) return List.of();
    List<String> names = statuses.stream().map(Enum::name).toList();
    return mapper
        .selectList(
            new LambdaQueryWrapper<KnowledgeDocumentEntity>()
                .in(KnowledgeDocumentEntity::getStatus, names)
                .orderByAsc(KnowledgeDocumentEntity::getUploadedAt))
        .stream()
        .map(this::toTask)
        .toList();
  }

  public List<KnowledgeDocumentTask> list(Long userId) {
    return listAll();
  }

  /** 返回共享知识库中的全部文档。 */
  public List<KnowledgeDocumentTask> listAll() {
    return mapper
        .selectList(
            new LambdaQueryWrapper<KnowledgeDocumentEntity>()
                .orderByDesc(KnowledgeDocumentEntity::getUploadedAt))
        .stream()
        .map(this::toTask)
        .toList();
  }

  public void remove(UUID id) {
    mapper.deleteById(id.toString());
  }

  public boolean contains(UUID id) {
    return mapper.selectById(id.toString()) != null;
  }

  private KnowledgeDocumentEntity toEntity(KnowledgeDocumentTask task) {
    KnowledgeDocumentEntity entity = new KnowledgeDocumentEntity();
    entity.setId(task.getId().toString());
    entity.setUserId(task.getUserId());
    entity.setFileName(task.getFileName());
    entity.setContentType(task.getContentType());
    entity.setFileSize(task.getSize());
    entity.setStoredPath(task.getStoredPath().toString());
    entity.setStatus(task.getStatus().name());
    entity.setPipelineVersion(task.getPipelineVersion());
    entity.setGraphSpace(task.getGraphSpace());
    entity.setProgress(task.getProgress());
    entity.setChunks(task.getChunks());
    entity.setProcessedChunks(task.getProcessedChunks());
    entity.setCurrentChunk(task.getCurrentChunk());
    entity.setEntities(task.getEntities());
    entity.setRelations(task.getRelations());
    entity.setErrorMessage(task.getError());
    entity.setUploadedAt(task.getUploadedAt());
    entity.setUpdatedAt(LocalDateTime.now());
    return entity;
  }

  private KnowledgeDocumentTask toTask(KnowledgeDocumentEntity entity) {
    return KnowledgeDocumentTask.rehydrate(
        UUID.fromString(entity.getId()),
        entity.getUserId(),
        entity.getFileName(),
        entity.getContentType(),
        value(entity.getFileSize()),
        Path.of(entity.getStoredPath()),
        entity.getUploadedAt(),
        KnowledgeDocumentStatus.valueOf(entity.getStatus()),
        value(entity.getProgress()),
        value(entity.getChunks()),
        value(entity.getProcessedChunks()),
        entity.getCurrentChunk(),
        value(entity.getEntities()),
        value(entity.getRelations()),
        entity.getErrorMessage(),
        value(entity.getPipelineVersion(), "legacy"),
        value(entity.getGraphSpace(), "legacy"));
  }

  private int value(Integer value) {
    return value == null ? 0 : value;
  }

  private long value(Long value) {
    return value == null ? 0L : value;
  }

  private String value(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value;
  }
}
