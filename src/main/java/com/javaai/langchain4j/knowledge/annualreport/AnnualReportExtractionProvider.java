package com.javaai.langchain4j.knowledge.annualreport;

/** Replaceable implementation boundary for extracting structured facts from a bank annual report. */
public interface AnnualReportExtractionProvider {

  /** Stable configuration ID, for example {@code builtin-mcp}. */
  String id();

  AnnualReportExtractionResult extract(AnnualReportExtractionRequest request);
}
