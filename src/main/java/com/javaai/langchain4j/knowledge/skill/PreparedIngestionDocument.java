/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.knowledge.skill;

import java.util.Map;

public record PreparedIngestionDocument(
    String text,
    String skillId,
    Map<String, Object> metadata,
    boolean replacesSourceText) {

  /** 兼容真正提供替代正文的摄取 Skill。 */
  public PreparedIngestionDocument(String text, String skillId, Map<String, Object> metadata) {
    this(text, skillId, metadata, true);
  }

  public PreparedIngestionDocument {
    if (text == null || text.isBlank()) throw new IllegalArgumentException("摄取Skill返回文本不能为空");
    if (skillId == null || skillId.isBlank()) throw new IllegalArgumentException("摄取Skill ID不能为空");
    metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
  }
}
