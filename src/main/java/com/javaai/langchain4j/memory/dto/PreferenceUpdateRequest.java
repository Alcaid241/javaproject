/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.memory.dto;

import java.util.List;

public record PreferenceUpdateRequest(
    List<String> preferredBanks,
    List<String> preferredMetrics,
    String preferredOutputFormat,
    String analysisDepth) {}
