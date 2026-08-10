package com.javaai.langchain4j.knowledge.metric;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetricNormalizerTest {

    private final MetricNormalizer normalizer = new MetricNormalizer(new MetricDictionary(new ObjectMapper()));

    @Test
    void normalizesMetricAlias() {
        MetricNormalizationResult result = normalizer.normalize(List.of("不良率", "NIM"));

        assertFalse(result.requiresClarification());
        assertEquals(List.of("NPL_RATIO", "NET_INTEREST_MARGIN"),
                result.normalizedMetrics().stream().map(BankMetricDefinition::code).toList());
    }

    @Test
    void detectsProvisionRatioAmbiguity() {
        MetricNormalizationResult result = normalizer.normalize(List.of("拨备率"));

        assertTrue(result.requiresClarification());
        assertEquals(2, result.ambiguous().get(0).candidates().size());
        assertTrue(normalizer.clarificationMessage(result).contains("拨备覆盖率"));
        assertTrue(normalizer.clarificationMessage(result).contains("贷款拨备率"));
    }
}
