/** 文件职责：定义对应领域允许使用的有限状态或分类值。 */
package com.javaai.langchain4j.agent.planning;

public enum TaskType {
  DOCUMENT_LOCATE,
  GRAPH_QUERY,
  SEMANTIC_SEARCH,
  METRIC_EXTRACT,
  METRIC_VALIDATE,
  METRIC_CALCULATE,
  BANK_COMPARE,
  RISK_SUMMARIZE,
  DOCUMENT_SUMMARIZE,
  CITATION_VALIDATE,
  ANSWER_GENERATE
}
