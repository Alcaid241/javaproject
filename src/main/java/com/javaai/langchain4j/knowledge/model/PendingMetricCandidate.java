/** 文件职责：保存等待用户明确确认的指标候选及其证据。 */
package com.javaai.langchain4j.knowledge.model;

public record PendingMetricCandidate(
    String candidateId,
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
    double confidence,
    String uncertaintyReason) {

  public RecalledMetricValue recalledValue() {
    return new RecalledMetricValue(
        candidateId,
        bankName,
        reportYear,
        metricCode,
        metricName,
        rawValue,
        numericValue,
        unit,
        scope,
        evidence,
        source,
        documentName,
        confidence);
  }
}
