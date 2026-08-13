/** 文件职责：定义关系数据库持久化实体及字段映射。 */
package com.javaai.langchain4j.knowledge.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("knowledge_document")
public class KnowledgeDocumentEntity {

  @TableId private String id;

  @TableField("user_id")
  private Long userId;

  @TableField("file_name")
  private String fileName;

  @TableField("content_type")
  private String contentType;

  @TableField("file_size")
  private Long fileSize;

  @TableField("stored_path")
  private String storedPath;

  private String status;
  @TableField("pipeline_version")
  private String pipelineVersion;
  @TableField("graph_space")
  private String graphSpace;
  private Integer progress;
  private Integer chunks;

  @TableField("processed_chunks")
  private Integer processedChunks;

  @TableField("current_chunk")
  private Integer currentChunk;

  private Integer entities;
  private Integer relations;

  @TableField("error_message")
  private String errorMessage;

  @TableField("uploaded_at")
  private LocalDateTime uploadedAt;

  @TableField("updated_at")
  private LocalDateTime updatedAt;

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public String getFileName() {
    return fileName;
  }

  public void setFileName(String fileName) {
    this.fileName = fileName;
  }

  public String getContentType() {
    return contentType;
  }

  public void setContentType(String contentType) {
    this.contentType = contentType;
  }

  public Long getFileSize() {
    return fileSize;
  }

  public void setFileSize(Long fileSize) {
    this.fileSize = fileSize;
  }

  public String getStoredPath() {
    return storedPath;
  }

  public void setStoredPath(String storedPath) {
    this.storedPath = storedPath;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getPipelineVersion() { return pipelineVersion; }
  public void setPipelineVersion(String pipelineVersion) { this.pipelineVersion = pipelineVersion; }
  public String getGraphSpace() { return graphSpace; }
  public void setGraphSpace(String graphSpace) { this.graphSpace = graphSpace; }

  public Integer getProgress() {
    return progress;
  }

  public void setProgress(Integer progress) {
    this.progress = progress;
  }

  public Integer getChunks() {
    return chunks;
  }

  public void setChunks(Integer chunks) {
    this.chunks = chunks;
  }

  public Integer getProcessedChunks() {
    return processedChunks;
  }

  public void setProcessedChunks(Integer processedChunks) {
    this.processedChunks = processedChunks;
  }

  public Integer getCurrentChunk() {
    return currentChunk;
  }

  public void setCurrentChunk(Integer currentChunk) {
    this.currentChunk = currentChunk;
  }

  public Integer getEntities() {
    return entities;
  }

  public void setEntities(Integer entities) {
    this.entities = entities;
  }

  public Integer getRelations() {
    return relations;
  }

  public void setRelations(Integer relations) {
    this.relations = relations;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public void setErrorMessage(String errorMessage) {
    this.errorMessage = errorMessage;
  }

  public LocalDateTime getUploadedAt() {
    return uploadedAt;
  }

  public void setUploadedAt(LocalDateTime uploadedAt) {
    this.uploadedAt = uploadedAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }
}
