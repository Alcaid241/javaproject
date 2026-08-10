/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.observability;

import java.util.List;

public record SkillCandidate(
    String executionId,
    boolean recommended,
    double score,
    List<String> workflow,
    List<String> reasons,
    String status) {}
