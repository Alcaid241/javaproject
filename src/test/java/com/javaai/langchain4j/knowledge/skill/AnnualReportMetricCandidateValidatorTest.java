package com.javaai.langchain4j.knowledge.skill;

import com.javaai.langchain4j.knowledge.annualreport.ValidatedMetricCandidate;
import com.javaai.langchain4j.knowledge.annualreport.provider.builtin.AnnualReportMetricCandidateValidator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AnnualReportMetricCandidateValidatorTest {
    private final AnnualReportMetricCandidateValidator validator =
            new AnnualReportMetricCandidateValidator(new MetricDictionary(new ObjectMapper()));

    @Test void normalizesChineseFinancialUnits() {
        var result = validator.validate("招商银行2025年报.pdf", List.of(Map.of(
                "metricCode", "OPERATING_REVENUE", "metricName", "营业收入", "page", 42,
                "evidence", "本集团营业收入为100.5亿元", "evidenceSource", "OCR"))).get(0);
        assertEquals(ValidatedMetricCandidate.Status.VALID, result.status());
        assertEquals(new BigDecimal("10050000000.0"), result.normalizedValue());
        assertEquals("元", result.normalizedUnit());
        assertEquals("GROUP", result.scope());
    }

    @Test void isolatesConflictingValuesForSameMetricYearAndScope() {
        List<Map<String, Object>> records = List.of(
                Map.of("metricCode", "OPERATING_REVENUE", "metricName", "营业收入", "page", 10,
                        "evidence", "本集团营业收入100亿元"),
                Map.of("metricCode", "OPERATING_REVENUE", "metricName", "营业收入", "page", 11,
                        "evidence", "本集团营业收入101亿元"));
        var result = validator.validate("某银行2025年报.pdf", records);
        assertEquals(2, result.stream().filter(item -> item.status() == ValidatedMetricCandidate.Status.CONFLICT).count());
    }

    @Test void retainsDuplicateEvidenceAndDoesNotTreatReportYearAsMetricValue() {
        Map<String, Object> record = Map.of(
                "metricCode", "OPERATING_REVENUE", "metricName", "营业收入", "page", 42,
                "matchedKeyword", "营业收入", "numbers", List.of("2024", "100亿元"),
                "evidence", "2024年本集团营业收入为100亿元");
        var result = validator.validate("招商银行2024年报.pdf", List.of(record, record));
        assertEquals(2, result.size());
        assertEquals(new BigDecimal("10000000000"), result.get(0).normalizedValue());
        assertEquals(ValidatedMetricCandidate.Status.VALID, result.get(0).status());
        assertEquals(ValidatedMetricCandidate.Status.DUPLICATE_EVIDENCE, result.get(1).status());
    }

    @Test void consumesParserBoundValueAndNormalizesTableUnit() {
        var result = validator.validate("平安银行2021年年度报告.pdf", List.of(Map.ofEntries(
                Map.entry("metricCode", "NET_PROFIT_ATTRIBUTABLE_TO_PARENT"),
                Map.entry("metricName", "归母净利润"), Map.entry("page", 20),
                Map.entry("rawValue", "10,132"), Map.entry("rawUnit", "百万元"),
                Map.entry("valueType", "AMOUNT"), Map.entry("scope", "BANK"),
                Map.entry("metricQualifier", "ATTRIBUTABLE_TO_PARENT"),
                Map.entry("bindingStatus", "BOUND"), Map.entry("periodType", "ANNUAL"),
                Map.entry("evidence", "归属于本行股东的净利润 10,132")))).get(0);

        assertEquals(ValidatedMetricCandidate.Status.VALID, result.status());
        assertEquals(new BigDecimal("10132000000"), result.normalizedValue());
        assertEquals("元", result.normalizedUnit());
    }

    @Test void separatesAnnualAndQuarterlyValuesInsteadOfCreatingConflict() {
        List<Map<String, Object>> records = List.of(
                Map.ofEntries(Map.entry("metricCode", "NET_PROFIT_ATTRIBUTABLE_TO_PARENT"),
                        Map.entry("metricName", "归母净利润"), Map.entry("page", 18),
                        Map.entry("rawValue", "36,336"), Map.entry("rawUnit", "百万元"),
                        Map.entry("valueType", "AMOUNT"), Map.entry("scope", "BANK"),
                        Map.entry("metricQualifier", "ATTRIBUTABLE_TO_PARENT"),
                        Map.entry("bindingStatus", "BOUND"), Map.entry("periodType", "ANNUAL"),
                        Map.entry("evidence", "归属于本行股东的净利润 36,336")),
                Map.ofEntries(Map.entry("metricCode", "NET_PROFIT_ATTRIBUTABLE_TO_PARENT"),
                        Map.entry("metricName", "归母净利润"), Map.entry("page", 20),
                        Map.entry("rawValue", "10,132"), Map.entry("rawUnit", "百万元"),
                        Map.entry("valueType", "AMOUNT"), Map.entry("scope", "BANK"),
                        Map.entry("metricQualifier", "ATTRIBUTABLE_TO_PARENT"),
                        Map.entry("bindingStatus", "BOUND"), Map.entry("periodType", "QUARTERLY"),
                        Map.entry("evidence", "分季度财务指标 归属于本行股东的净利润 10,132")));

        var result = validator.validate("平安银行2021年年度报告.pdf", records);

        assertEquals(ValidatedMetricCandidate.Status.VALID, result.get(0).status());
        assertEquals(ValidatedMetricCandidate.Status.AMBIGUOUS_PERIOD, result.get(1).status());
    }

    @Test void isolatesUnitAndScopeProblemsWithoutPoisoningValidAmount() {
        List<Map<String, Object>> records = List.of(
                Map.ofEntries(Map.entry("metricCode", "NET_PROFIT"),
                        Map.entry("metricName", "净利润"), Map.entry("page", 26),
                        Map.entry("rawValue", "363.36"), Map.entry("rawUnit", "亿元"),
                        Map.entry("valueType", "AMOUNT"), Map.entry("scope", "GROUP"),
                        Map.entry("metricQualifier", "STANDARD"), Map.entry("bindingStatus", "BOUND"),
                        Map.entry("periodType", "ANNUAL"), Map.entry("evidence", "本集团实现净利润363.36亿元")),
                Map.ofEntries(Map.entry("metricCode", "NET_PROFIT"),
                        Map.entry("metricName", "净利润"), Map.entry("page", 28),
                        Map.entry("rawValue", "2.74"), Map.entry("rawUnit", "%"),
                        Map.entry("valueType", "AMOUNT"), Map.entry("scope", "UNKNOWN"),
                        Map.entry("metricQualifier", "STANDARD"), Map.entry("bindingStatus", "UNIT_MISMATCH"),
                        Map.entry("periodType", "ANNUAL"), Map.entry("evidence", "净利差2.74%")));

        var result = validator.validate("平安银行2021年年度报告.pdf", records);

        assertEquals(ValidatedMetricCandidate.Status.VALID, result.get(0).status());
        assertEquals(ValidatedMetricCandidate.Status.UNIT_MISMATCH, result.get(1).status());
    }
}
