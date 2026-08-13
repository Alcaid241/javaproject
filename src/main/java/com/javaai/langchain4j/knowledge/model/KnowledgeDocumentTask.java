/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.model;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;

public class KnowledgeDocumentTask {

  private final UUID id;
  private final Long userId;
  private final String fileName;
  private final String contentType;
  private final long size;
  private final Path storedPath;
  private final LocalDateTime uploadedAt;
  private final String pipelineVersion;
  private final String graphSpace;
  private volatile KnowledgeDocumentStatus status;
  private volatile int progress;
  private volatile int chunks;
  private volatile int processedChunks;
  private volatile Integer currentChunk;
  private volatile int entities;
  private volatile int relations;
  private volatile String error;

  public KnowledgeDocumentTask(
      UUID id, Long userId, String fileName, String contentType, long size, Path storedPath) {
    this(id, userId, fileName, contentType, size, storedPath, "legacy", "legacy");
  }

  public KnowledgeDocumentTask(
      UUID id, Long userId, String fileName, String contentType, long size, Path storedPath,
      String pipelineVersion, String graphSpace) {
    this.id = id;
    this.userId = userId;
    this.fileName = fileName;
    this.contentType = contentType;
    this.size = size;
    this.storedPath = storedPath;
    this.uploadedAt = LocalDateTime.now();
    this.pipelineVersion = pipelineVersion;
    this.graphSpace = graphSpace;
    this.status = KnowledgeDocumentStatus.QUEUED;
  }

  public static KnowledgeDocumentTask restored(
      UUID id,
      Long userId,
      String fileName,
      String contentType,
      long size,
      Path storedPath,
      int chunks,
      int entities,
      int relations) {
    KnowledgeDocumentTask task =
        new KnowledgeDocumentTask(id, userId, fileName, contentType, size, storedPath);
    task.complete(chunks, entities, relations);
    return task;
  }

  public static KnowledgeDocumentTask rehydrate(
      UUID id,
      Long userId,
      String fileName,
      String contentType,
      long size,
      Path storedPath,
      LocalDateTime uploadedAt,
      KnowledgeDocumentStatus status,
      int progress,
      int chunks,
      int processedChunks,
      Integer currentChunk,
      int entities,
      int relations,
      String error,
      String pipelineVersion,
      String graphSpace) {
    return new KnowledgeDocumentTask(
        id,
        userId,
        fileName,
        contentType,
        size,
        storedPath,
        uploadedAt,
        status,
        progress,
        chunks,
        processedChunks,
        currentChunk,
        entities,
        relations,
        error,
        pipelineVersion,
        graphSpace);
  }

  private KnowledgeDocumentTask(
      UUID id,
      Long userId,
      String fileName,
      String contentType,
      long size,
      Path storedPath,
      LocalDateTime uploadedAt,
      KnowledgeDocumentStatus status,
      int progress,
      int chunks,
      int processedChunks,
      Integer currentChunk,
      int entities,
      int relations,
      String error,
      String pipelineVersion,
      String graphSpace) {
    this.id = id;
    this.userId = userId;
    this.fileName = fileName;
    this.contentType = contentType;
    this.size = size;
    this.storedPath = storedPath;
    this.uploadedAt = uploadedAt;
    this.pipelineVersion = pipelineVersion == null ? "legacy" : pipelineVersion;
    this.graphSpace = graphSpace == null ? this.pipelineVersion : graphSpace;
    this.status = status;
    this.progress = progress;
    this.chunks = chunks;
    this.processedChunks = processedChunks;
    this.currentChunk = currentChunk;
    this.entities = entities;
    this.relations = relations;
    this.error = error;
  }

  public UUID getId() {
    return id;
  }

  public Long getUserId() {
    return userId;
  }

  public String getFileName() {
    return fileName;
  }

  public String getContentType() {
    return contentType;
  }

  public long getSize() {
    return size;
  }

  public Path getStoredPath() {
    return storedPath;
  }

  public LocalDateTime getUploadedAt() {
    return uploadedAt;
  }

  public String getPipelineVersion() { return pipelineVersion; }

  public String getGraphSpace() { return graphSpace; }

  public KnowledgeDocumentStatus getStatus() {
    return status;
  }

  public int getProgress() {
    return progress;
  }

  public int getChunks() {
    return chunks;
  }

  public int getProcessedChunks() {
    return processedChunks;
  }

  public Integer getCurrentChunk() {
    return currentChunk;
  }

  public int getEntities() {
    return entities;
  }

  public int getRelations() {
    return relations;
  }

  public String getError() {
    return error;
  }

  public void start() {
    status = KnowledgeDocumentStatus.PARSING;
    progress = Math.max(progress, 5);
    error = null;
  }

  public void resetForReparse() {
    status = KnowledgeDocumentStatus.QUEUED;
    progress = 0;
    chunks = 0;
    processedChunks = 0;
    currentChunk = null;
    entities = 0;
    relations = 0;
    error = null;
  }

  public void beginExtraction(int totalChunks, int processedChunks) {
    status = KnowledgeDocumentStatus.EXTRACTING;
    chunks = totalChunks;
    this.processedChunks = processedChunks;
    updateChunkProgress(processedChunks, totalChunks);
  }

  public void markChunkProcessed(int processedChunks, int totalChunks) {
    status = KnowledgeDocumentStatus.EXTRACTING;
    chunks = totalChunks;
    this.processedChunks = processedChunks;
    updateChunkProgress(processedChunks, totalChunks);
  }

  public void markCurrentChunk(int chunkIndex) {
    this.currentChunk = chunkIndex;
  }

  public void beginGraphWrite() {
    status = KnowledgeDocumentStatus.WRITING_GRAPH;
    progress = Math.max(progress, 96);
  }

  public void updateProgress(int progress) {
    this.progress = Math.max(this.progress, Math.min(progress, 99));
  }

  public void complete(int chunks, int entities, int relations) {
    this.chunks = chunks;
    this.processedChunks = chunks;
    this.currentChunk = null;
    this.entities = entities;
    this.relations = relations;
    this.progress = 100;
    this.status = KnowledgeDocumentStatus.COMPLETED;
  }

  public void fail(String error) {
    this.status = KnowledgeDocumentStatus.FAILED;
    this.error = error;
  }

  public void requestCancellation() {
    this.status = KnowledgeDocumentStatus.CANCELLING;
  }

  public void cancel() {
    this.status = KnowledgeDocumentStatus.CANCELLED;
    this.error = null;
  }

  public void markDeleting() {
    this.status = KnowledgeDocumentStatus.DELETING;
    this.error = null;
  }

  public void markDeleteFailed(String error) {
    this.status = KnowledgeDocumentStatus.DELETING;
    this.error = error;
  }

  private void updateChunkProgress(int processedChunks, int totalChunks) {
    if (totalChunks <= 0) {
      progress = Math.max(progress, 15);
      return;
    }
    int calculated = 15 + (int) ((processedChunks / (double) totalChunks) * 80);
    progress = Math.max(progress, Math.min(calculated, 95));
  }
}
