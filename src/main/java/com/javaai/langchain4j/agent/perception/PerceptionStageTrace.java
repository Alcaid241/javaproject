/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.perception;

import com.javaai.langchain4j.contract.VersionedContract;

public record PerceptionStageTrace(String stage, String outcome, long durationMs, boolean terminal)
    implements VersionedContract {}
