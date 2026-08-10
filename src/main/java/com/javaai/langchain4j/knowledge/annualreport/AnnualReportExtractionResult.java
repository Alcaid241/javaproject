package com.javaai.langchain4j.knowledge.annualreport;

import java.util.List;
import java.util.Map;

/** Explicit provider output; providers must not use persistence side effects to hand results off. */
public record AnnualReportExtractionResult(
    String providerId,
    String providerVersion,
    List<ValidatedMetricCandidate> candidates,
    Map<String, Object> metadata) {

  public AnnualReportExtractionResult {
    if (providerId == null || providerId.isBlank())
      throw new IllegalArgumentException("年报提取方案ID不能为空");
    providerVersion = providerVersion == null || providerVersion.isBlank() ? "1.0.0" : providerVersion;
    candidates = candidates == null ? List.of() : List.copyOf(candidates);
    metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
  }
}
