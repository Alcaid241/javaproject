package com.javaai.langchain4j.knowledge.metric;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MetricValueUnitNormalizerTest {
  @Test
  void normalizesAllMonetaryScalesToMillionYuan() {
    assertNormalized("874", "874000000", "元");
    assertNormalized("44508", "445.08", "亿元");
    assertNormalized("100", "100000", "千元");
    assertNormalized("100", "10000", "万元");
  }

  @Test
  void leavesPercentageUnchanged() {
    var value = MetricValueUnitNormalizer.normalize(new BigDecimal("1.06"), "%");
    assertEquals(new BigDecimal("1.06"), value.value());
    assertEquals("%", value.unit());
  }

  private void assertNormalized(String expected, String value, String unit) {
    var normalized = MetricValueUnitNormalizer.normalize(new BigDecimal(value), unit);
    assertEquals(0, new BigDecimal(expected).compareTo(normalized.value()));
    assertEquals("百万元", normalized.unit());
  }
}
