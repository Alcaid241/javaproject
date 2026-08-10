/** 文件职责：定义对应领域允许使用的有限状态或分类值。 */
package com.javaai.langchain4j.agent.perception;

public enum OutputFormat {
  DEFAULT,
  TEXT,
  TABLE,
  TABLE_AND_ANALYSIS,
  RISK_BRIEF,
  REPORT,
  PPT_OUTLINE,
  JSON
}
