/** 文件职责：定义对应领域允许使用的有限状态或分类值。 */
package com.javaai.langchain4j.agent.reflection;

public record ReflectionRecommendation(
    String code, String priority, String targetModule, String reason, String proposedAction) {}
