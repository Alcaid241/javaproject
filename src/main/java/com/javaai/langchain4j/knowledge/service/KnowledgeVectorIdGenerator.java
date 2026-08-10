/** 文件职责：为新入库和历史迁移的知识切片生成一致的向量标识。 */
package com.javaai.langchain4j.knowledge.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/** 根据文档名、图谱切片 ID 和正文生成可重复计算的 SHA-256 标识。 */
@Component
public class KnowledgeVectorIdGenerator {

  public String generate(String documentName, String chunkId, String text) {
    String value = "vector:" + safe(documentName) + ":" + safe(chunkId) + ":" + safe(text);
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException("无法生成向量标识", exception);
    }
  }

  private String safe(String value) {
    return value == null ? "" : value;
  }
}
