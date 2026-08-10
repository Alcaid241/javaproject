/** 文件职责：定义历史向量迁移的批次统计和失败摘要。 */
package com.javaai.langchain4j.knowledge.dto;

import java.util.List;

public record VectorMigrationResult(
    long total,
    int offset,
    int scanned,
    int succeeded,
    int failed,
    int nextOffset,
    boolean complete,
    String targetNamespace,
    List<String> failures) {

  public VectorMigrationResult {
    failures = failures == null ? List.of() : List.copyOf(failures);
  }
}
