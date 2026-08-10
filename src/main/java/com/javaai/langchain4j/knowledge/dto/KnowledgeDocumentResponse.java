/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.knowledge.dto;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.time.LocalDateTime;
import java.util.UUID;

public record KnowledgeDocumentResponse(
    UUID id,
    String name,
    long size,
    String type,
    String status,
    int progress,
    LocalDateTime uploadedAt,
    int chunks,
    int processedChunks,
    Integer currentChunk,
    int entities,
    int relations,
    String error) {
  public static KnowledgeDocumentResponse from(KnowledgeDocumentTask task) {
    String fileName = task.getFileName();
    int separator = fileName.lastIndexOf('.');
    String type = separator < 0 ? "" : fileName.substring(separator + 1).toUpperCase();
    return new KnowledgeDocumentResponse(
        task.getId(),
        fileName,
        task.getSize(),
        type,
        task.getStatus().name().toLowerCase(),
        task.getProgress(),
        task.getUploadedAt(),
        task.getChunks(),
        task.getProcessedChunks(),
        task.getCurrentChunk(),
        task.getEntities(),
        task.getRelations(),
        task.getError());
  }
}
