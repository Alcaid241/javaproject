/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.skill;

import com.javaai.langchain4j.agent.perception.PerceptionResult;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import java.util.Map;

public record SkillContext(
    String executionId,
    Long userId,
    Long conversationId,
    String userMessage,
    PerceptionResult perception,
    MetricNormalizationResult metrics,
    Map<String, SkillResult> observations) {
  public SkillContext {
    observations = observations == null ? Map.of() : Map.copyOf(observations);
  }
}
