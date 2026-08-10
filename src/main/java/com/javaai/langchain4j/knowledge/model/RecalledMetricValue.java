/** 文件职责：表示从向量原文中结构化抽取、尚未写入图谱的指标值。 */
package com.javaai.langchain4j.knowledge.model;

public record RecalledMetricValue(
    String vectorId,
    String bankName,
    Integer reportYear,
    String metricCode,
    String metricName,
    String rawValue,
    Double numericValue,
    String unit,
    String scope,
    String evidence,
    String source,
    String documentName,
    double vectorScore) {}
