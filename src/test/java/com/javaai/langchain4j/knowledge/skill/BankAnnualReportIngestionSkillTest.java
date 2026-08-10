package com.javaai.langchain4j.knowledge.skill;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.mcp.McpToolClient;
import com.javaai.langchain4j.mcp.McpToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class BankAnnualReportIngestionSkillTest {
    @TempDir Path temp;

    @Test void preparesPageAwareEvidenceForUploadPipeline() throws Exception {
        ObjectMapper json = new ObjectMapper();
        Path pdf = Files.write(temp.resolve("招商银行2025年报.pdf"), new byte[]{1});
        KnowledgeDocumentTask document = new KnowledgeDocumentTask(UUID.randomUUID(), 7L,
                pdf.getFileName().toString(), "application/pdf", 1, pdf);
        McpToolClient client = (name, request) -> {
            assertEquals("annual_report.extract_metrics", name);
            assertEquals("chapters", request.arguments().get("scanMode"));
            assertFalse(((java.util.List<?>) request.arguments().get("metricCatalog")).isEmpty());
            return McpToolResult.ok(name, """
                    {"status":"COMPLETED","routing":{"method":"bookmarks"},
                     "coverage":{"pagesScanned":80,"pagesHit":1},"timing":{"totalMs":20},
                     "records":[{"metricCode":"OPERATING_REVENUE","metricName":"营业收入",
                     "page":42,"source":"招商银行2025年报.pdf","section":"管理层讨论与分析",
                     "matchedKeyword":"营业收入","unit":"元","scope":"合并口径",
                     "evidence":"本集团实现营业收入3375亿元"}]}
                    """);
        };
        BankAnnualReportIngestionSkill skill = new BankAnnualReportIngestionSkill(
                client, json, new MetricDictionary(json), new AnnualReportMetricCandidateValidator(new MetricDictionary(json)),
                mock(AnnualReportMetricCandidateStore.class), true, "annual_report.extract_metrics", "");

        Optional<PreparedIngestionDocument> result = skill.execute(document);

        assertTrue(result.isPresent());
        assertEquals("knowledge.bank-annual-report.ingest", result.get().skillId());
        assertTrue(result.get().replacesSourceText());
        assertTrue(result.get().text().contains("PDF页码: 42"));
        assertTrue(result.get().text().contains("原文证据: 本集团实现营业收入3375亿元"));
    }

    @Test void failsInsteadOfScanningFullPdfWhenMcpIsUnavailable() throws Exception {
        ObjectMapper json = new ObjectMapper();
        Path pdf = Files.write(temp.resolve("report.pdf"), new byte[]{1});
        KnowledgeDocumentTask document = new KnowledgeDocumentTask(UUID.randomUUID(), 7L,
                "report.pdf", "application/pdf", 1, pdf);
        McpToolClient client = (name, request) -> McpToolResult.fail(name, "offline");
        BankAnnualReportIngestionSkill skill = new BankAnnualReportIngestionSkill(
                client, json, new MetricDictionary(json), new AnnualReportMetricCandidateValidator(new MetricDictionary(json)),
                mock(AnnualReportMetricCandidateStore.class), true, "annual_report.extract_metrics", "");

        IllegalStateException error =
                assertThrows(IllegalStateException.class, () -> skill.execute(document));
        assertTrue(error.getMessage().contains("Python"));
    }

    @Test void doesNotInterceptNonPdfDocuments() {
        ObjectMapper json = new ObjectMapper();
        BankAnnualReportIngestionSkill skill = new BankAnnualReportIngestionSkill(
                (name, request) -> fail("MCP must not be called"), json,
                new MetricDictionary(json), new AnnualReportMetricCandidateValidator(new MetricDictionary(json)),
                mock(AnnualReportMetricCandidateStore.class), true, "annual_report.extract_metrics", "");
        KnowledgeDocumentTask document = new KnowledgeDocumentTask(UUID.randomUUID(), 7L,
                "notes.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                1, temp.resolve("notes.docx"));

        assertFalse(skill.supports(document));
        assertTrue(skill.execute(document).isEmpty());
    }

    @Test void mapsHostUploadPathToReadOnlyParserVolume() throws Exception {
        ObjectMapper json = new ObjectMapper();
        Path pdf = Files.write(temp.resolve("document.pdf"), new byte[]{1});
        KnowledgeDocumentTask document = new KnowledgeDocumentTask(UUID.randomUUID(), 7L,
                "招商银行2025年报.pdf", "application/pdf", 1, pdf);
        McpToolClient client = (name, request) -> {
            assertEquals("file:/data/knowledge/7/document.pdf", request.arguments().get("fileUri"));
            return McpToolResult.ok(name, """
                    {"status":"COMPLETED","records":[{"metricCode":"OPERATING_REVENUE",
                    "metricName":"营业收入","page":42,"evidence":"本集团2025年营业收入100亿元",
                    "evidenceSource":"NATIVE_TEXT"}]}
                    """);
        };
        BankAnnualReportIngestionSkill skill = new BankAnnualReportIngestionSkill(client, json,
                new MetricDictionary(json), new AnnualReportMetricCandidateValidator(new MetricDictionary(json)),
                mock(AnnualReportMetricCandidateStore.class), true, "annual_report.extract_metrics",
                "file:///data/knowledge");

        assertTrue(skill.execute(document).isPresent());
    }
}
