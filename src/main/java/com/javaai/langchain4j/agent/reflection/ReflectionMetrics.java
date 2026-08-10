/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.reflection;

public record ReflectionMetrics(
    long executions,
    double executionFailureRate,
    double retrievalHitRate,
    double skillRetryRate,
    long rejectedClaims,
    double averageSkillDurationMs) {}
