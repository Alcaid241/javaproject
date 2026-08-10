/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.reflection;

import java.time.LocalDateTime;
import java.util.List;

public record ReflectionReport(
    String id,
    LocalDateTime windowStart,
    LocalDateTime windowEnd,
    ReflectionMetrics metrics,
    List<ReflectionRecommendation> recommendations,
    String status,
    LocalDateTime createdAt) {}
