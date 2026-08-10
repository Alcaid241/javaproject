/** 文件职责：定义写入向量库的正文、证据来源和原文档名称。 */
package com.javaai.langchain4j.knowledge.model;

/**
 * 向量库中的最小知识切片。
 *
 * @param id 向量记录的稳定标识
 * @param text 用于生成向量的正文，不包含已抽离的来源标记
 * @param source 从原切片中抽离出的证据来源，未识别到时为空字符串
 * @param documentName 原始文档名称
 */
public record KnowledgeVectorSegment(String id, String text, String source, String documentName) {

  public KnowledgeVectorSegment {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("向量记录ID不能为空");
    }
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("向量正文不能为空");
    }
    if (documentName == null || documentName.isBlank()) {
      throw new IllegalArgumentException("原文档名称不能为空");
    }
    id = id.trim();
    text = text.trim();
    source = source == null ? "" : source.trim();
    documentName = documentName.trim();
  }
}
