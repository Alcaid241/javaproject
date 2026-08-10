/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.model;

public record ExtractedMetricValue(
    String bankName,
    Integer reportYear,
    String metricName,
    String rawValue,
    Double numericValue,
    String unit,
    String scope,
    String evidence,
    Double confidence) {}
