package com.javaai.langchain4j.knowledge.annualreport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AnnualReportExtractionSelectorTest {

  @Test
  void selectsConfiguredProvider() {
    AnnualReportExtractionProvider first = provider("first");
    AnnualReportExtractionProvider second = provider("second");

    AnnualReportExtractionSelector selector =
        new AnnualReportExtractionSelector(List.of(first, second), "second");

    assertEquals("second", selector.selectedProviderId());
    assertEquals("second", selector.extract(null).providerId());
  }

  @Test
  void rejectsUnknownProvider() {
    var error =
        assertThrows(
            IllegalStateException.class,
            () -> new AnnualReportExtractionSelector(List.of(provider("builtin-mcp")), "missing"));

    assertEquals(
        "Unknown annual-report extraction provider 'missing'; available providers: [builtin-mcp]",
        error.getMessage());
  }

  @Test
  void rejectsDuplicateProviderIds() {
    assertThrows(
        IllegalStateException.class,
        () ->
            new AnnualReportExtractionSelector(
                List.of(provider("duplicate"), provider("duplicate")), "duplicate"));
  }

  private AnnualReportExtractionProvider provider(String id) {
    return new AnnualReportExtractionProvider() {
      @Override
      public String id() {
        return id;
      }

      @Override
      public AnnualReportExtractionResult extract(AnnualReportExtractionRequest request) {
        return new AnnualReportExtractionResult(id, "test", List.of(), Map.of());
      }
    };
  }
}
