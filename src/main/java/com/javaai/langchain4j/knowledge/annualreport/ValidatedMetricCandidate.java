/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.knowledge.annualreport;

import java.math.BigDecimal;
import java.util.List;

public record ValidatedMetricCandidate(
    String metricCode,
    String metricName,
    String rawValue,
    String rawUnit,
    BigDecimal normalizedValue,
    String normalizedUnit,
    int reportYear,
    String scope,
    String valueType,
    String qualifier,
    String bindingStatus,
    String periodType,
    int page,
    String evidence,
    String evidenceSource,
    Status status,
    List<String> issues) {
  public enum Status {
    VALID,
    CONFLICT,
    AMBIGUOUS_SCOPE,
    AMBIGUOUS_PERIOD,
    UNIT_MISMATCH,
    METRIC_MISMATCH,
    DUPLICATE_EVIDENCE,
    REJECTED
  }

  public ValidatedMetricCandidate withStatus(Status newStatus, String issue) {
    java.util.ArrayList<String> updated = new java.util.ArrayList<>(issues);
    updated.add(issue);
    return new ValidatedMetricCandidate(
        metricCode,
        metricName,
        rawValue,
        rawUnit,
        normalizedValue,
        normalizedUnit,
        reportYear,
        scope,
        valueType,
        qualifier,
        bindingStatus,
        periodType,
        page,
        evidence,
        evidenceSource,
        newStatus,
        List.copyOf(updated));
  }
}
