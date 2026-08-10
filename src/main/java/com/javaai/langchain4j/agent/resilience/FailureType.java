/** 文件职责：定义对应领域允许使用的有限状态或分类值。 */
package com.javaai.langchain4j.agent.resilience;

public enum FailureType {
  LLM_TIMEOUT,
  JSON_PARSE,
  NEO4J_CONNECTION,
  EMPTY_RETRIEVAL,
  MISSING_PARAMETER,
  PERMISSION_DENIED,
  TRANSIENT,
  PERMANENT
}
