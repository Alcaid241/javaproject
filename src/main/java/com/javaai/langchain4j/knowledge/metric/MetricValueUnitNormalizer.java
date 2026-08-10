package com.javaai.langchain4j.knowledge.metric;

import java.math.BigDecimal;

/** Normalizes monetary values for graph storage while leaving non-monetary metrics unchanged. */
public final class MetricValueUnitNormalizer {
  private static final BigDecimal ONE_MILLION = new BigDecimal("1000000");

  private MetricValueUnitNormalizer() {}

  public static NormalizedValue normalize(BigDecimal value, String unit) {
    if (value == null) return new NormalizedValue(null, safe(unit));
    BigDecimal multiplier = multiplier(unit);
    if (multiplier == null) return new NormalizedValue(value, safe(unit));
    return new NormalizedValue(
        value.multiply(multiplier).divide(ONE_MILLION).stripTrailingZeros(), "百万元");
  }

  public static NormalizedValue normalize(Double value, String unit) {
    return normalize(value == null ? null : BigDecimal.valueOf(value), unit);
  }

  private static BigDecimal multiplier(String unit) {
    return switch (safe(unit)) {
      case "元" -> BigDecimal.ONE;
      case "千元" -> new BigDecimal("1000");
      case "万元" -> new BigDecimal("10000");
      case "百万元" -> ONE_MILLION;
      case "亿元" -> new BigDecimal("100000000");
      default -> null;
    };
  }

  private static String safe(String value) {
    return value == null ? "" : value.trim();
  }

  public record NormalizedValue(BigDecimal value, String unit) {}
}
