package com.javaai.langchain4j.knowledge.annualreport.provider.builtin;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.annualreport.AnnualReportExtractionRequest;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.annualreport.ValidatedMetricCandidate;
import com.javaai.langchain4j.mcp.McpToolClient;
import com.javaai.langchain4j.mcp.McpToolResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuiltinMcpAnnualReportExtractionProviderTest {
  @TempDir Path temp;

  @Test
  void returnsValidatedCandidatesWithoutPersistenceSideEffects() throws Exception {
    ObjectMapper json = new ObjectMapper();
    Path pdf = Files.write(temp.resolve("招商银行2025年报.pdf"), new byte[] {1});
    KnowledgeDocumentTask document =
        new KnowledgeDocumentTask(
            UUID.randomUUID(), 7L, pdf.getFileName().toString(), "application/pdf", 1, pdf);
    McpToolClient client =
        (name, request) -> {
          assertEquals("annual_report.extract_metrics", name);
          assertEquals("chapters", request.arguments().get("scanMode"));
          assertFalse(((java.util.List<?>) request.arguments().get("metricCatalog")).isEmpty());
          return McpToolResult.ok(
              name,
              """
              {"status":"COMPLETED","routing":{"method":"bookmarks"},
               "records":[{"metricCode":"OPERATING_REVENUE","metricName":"营业收入",
               "page":42,"rawValue":"375","rawUnit":"亿元","reportYear":2025,
               "scope":"GROUP","periodType":"ANNUAL","bindingStatus":"EXACT",
               "evidenceSource":"NATIVE_TEXT","evidence":"本集团2025年营业收入375亿元"}]}
              """);
        };
    BuiltinMcpAnnualReportExtractionProvider provider = provider(client, json, "");

    var result = provider.extract(AnnualReportExtractionRequest.from(document));

    assertEquals("builtin-mcp", result.providerId());
    assertEquals(1, result.candidates().size());
    assertEquals(ValidatedMetricCandidate.Status.VALID, result.candidates().get(0).status());
    assertEquals(42, result.candidates().get(0).page());
  }

  @Test
  void failsWhenMcpIsUnavailable() throws Exception {
    ObjectMapper json = new ObjectMapper();
    Path pdf = Files.write(temp.resolve("report.pdf"), new byte[] {1});
    KnowledgeDocumentTask document =
        new KnowledgeDocumentTask(UUID.randomUUID(), 7L, "report.pdf", "application/pdf", 1, pdf);
    BuiltinMcpAnnualReportExtractionProvider provider =
        provider((name, request) -> McpToolResult.fail(name, "offline"), json, "");

    IllegalStateException error =
        assertThrows(
            IllegalStateException.class,
            () -> provider.extract(AnnualReportExtractionRequest.from(document)));
    assertTrue(error.getMessage().contains("Python"));
  }

  @Test
  void rejectsNonPdfDocuments() {
    ObjectMapper json = new ObjectMapper();
    KnowledgeDocumentTask document =
        new KnowledgeDocumentTask(
            UUID.randomUUID(), 7L, "notes.docx", "application/vnd.openxmlformats", 1,
            temp.resolve("notes.docx"));

    assertThrows(
        IllegalArgumentException.class,
        () ->
            provider((name, request) -> fail("MCP must not be called"), json, "")
                .extract(AnnualReportExtractionRequest.from(document)));
  }

  private BuiltinMcpAnnualReportExtractionProvider provider(
      McpToolClient client, ObjectMapper json, String documentRoot) {
    MetricDictionary dictionary = new MetricDictionary(json);
    return new BuiltinMcpAnnualReportExtractionProvider(
        client,
        json,
        dictionary,
        new AnnualReportMetricCandidateValidator(dictionary),
        "annual_report.extract_metrics",
        documentRoot);
  }
}
