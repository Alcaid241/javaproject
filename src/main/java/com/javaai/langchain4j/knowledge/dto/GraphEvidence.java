/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.knowledge.dto;

public record GraphEvidence(
    String sourceName,
    String sourceType,
    String relationType,
    String targetName,
    String targetType,
    String evidence,
    String documentName,
    String chunkText) {
  public String toContextText() {
    StringBuilder context = new StringBuilder();
    context.append("【知识图谱检索结果】\n");
    context.append("实体：").append(sourceName).append("（").append(sourceType).append("）\n");

    if (relationType != null
        && !relationType.isBlank()
        && targetName != null
        && !targetName.isBlank()) {
      context
          .append("图谱关联：")
          .append(sourceName)
          .append(" —[")
          .append(relationType)
          .append("]— ")
          .append(targetName)
          .append("（")
          .append(targetType)
          .append("）\n");
    }
    if (evidence != null && !evidence.isBlank()) {
      context.append("关系证据：").append(evidence).append("\n");
    }
    if (documentName != null && !documentName.isBlank()) {
      context.append("来源文档：").append(documentName).append("\n");
    }
    if (chunkText != null && !chunkText.isBlank()) {
      context.append("来源原文：").append(chunkText);
    }
    return context.toString();
  }
}
