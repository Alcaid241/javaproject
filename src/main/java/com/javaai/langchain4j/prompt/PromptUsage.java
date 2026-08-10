/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.prompt;

public record PromptUsage(
    PromptDescriptor descriptor, long resolutionCount, boolean usedAtRuntime) {}
