/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.knowledge.evidence;

import java.util.Map;

public record KnowledgeEvidence(
    String id,
    EvidenceSource source,
    String documentName,
    String text,
    double score,
    Map<String, Object> metadata) {
  public KnowledgeEvidence {
    metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
  }

  public String toContextText() {
    String document = documentName == null || documentName.isBlank() ? "未知文档" : documentName;
    return "【证据来源：" + source + "｜文档：" + document + "】\n" + text;
  }
}
