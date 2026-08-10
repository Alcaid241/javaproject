package com.javaai.langchain4j.knowledge.annualreport;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Selects exactly one annual-report extraction implementation from configuration. */
@Component
public class AnnualReportExtractionSelector {
  private final AnnualReportExtractionProvider selected;

  public AnnualReportExtractionSelector(
      List<AnnualReportExtractionProvider> providers,
      @Value("${annual-report.extraction.provider:builtin-mcp}") String selectedId) {
    Map<String, AnnualReportExtractionProvider> byId = new LinkedHashMap<>();
    for (AnnualReportExtractionProvider provider : providers) {
      if (provider.id() == null || provider.id().isBlank()) {
        throw new IllegalStateException(
            "Annual-report extraction provider ID must not be blank: "
                + provider.getClass().getName());
      }
      if (byId.putIfAbsent(provider.id(), provider) != null) {
        throw new IllegalStateException(
            "Duplicate annual-report extraction provider ID: " + provider.id());
      }
    }
    this.selected = byId.get(selectedId);
    if (this.selected == null) {
      throw new IllegalStateException(
          "Unknown annual-report extraction provider '"
              + selectedId
              + "'; available providers: "
              + byId.keySet());
    }
  }

  public AnnualReportExtractionResult extract(AnnualReportExtractionRequest request) {
    AnnualReportExtractionResult result = selected.extract(request);
    if (!selected.id().equals(result.providerId())) {
      throw new IllegalStateException(
          "Annual-report provider result ID mismatch: expected "
              + selected.id()
              + " but got "
              + result.providerId());
    }
    return result;
  }

  public String selectedProviderId() {
    return selected.id();
  }
}
