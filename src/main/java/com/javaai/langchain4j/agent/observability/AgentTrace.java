/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.observability;

import com.javaai.langchain4j.agent.task.AgentTaskEvent;
import java.util.List;
import java.util.Map;

public record AgentTrace(
    String executionId,
    List<AgentTaskEvent> timeline,
    Map<String, Object> metrics,
    SkillCandidate candidate) {}
