/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.prompt;

public record PromptGovernanceEntry(
    PromptDescriptor descriptor, String lifecycle, String consumer, long resolutionCount) {}
