/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.knowledge.dto;

public record BankMetricPoint(
    String bank,
    int year,
    String metricCode,
    String metricName,
    double value,
    String unit,
    String evidence,
    String documentName) {}
