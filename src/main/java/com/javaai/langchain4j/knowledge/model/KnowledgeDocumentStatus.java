/** 文件职责：定义对应领域允许使用的有限状态或分类值。 */
package com.javaai.langchain4j.knowledge.model;

public enum KnowledgeDocumentStatus {
  QUEUED,
  PARSING,
  EXTRACTING,
  WRITING_GRAPH,
  COMPLETED,
  FAILED,
  CANCELLING,
  CANCELLED,
  DELETING
}
