/** 文件职责：承载查询驱动指标补全所需的银行、年度和指标范围。 */
package com.javaai.langchain4j.knowledge.metric;

import java.util.List;
import java.util.Map;

public record MetricQuery(
    String question,
    List<String> banks,
    List<Integer> years,
    List<String> metricCodes,
    List<String> metricNames) {

  public MetricQuery {
    question = question == null ? "" : question;
    banks = banks == null ? List.of() : List.copyOf(banks);
    years = years == null ? List.of() : List.copyOf(years);
    metricCodes = metricCodes == null ? List.of() : List.copyOf(metricCodes);
    metricNames = metricNames == null ? List.of() : List.copyOf(metricNames);
  }

  public static MetricQuery from(String question, Map<String, Object> input) {
    Map<String, Object> values = input == null ? Map.of() : input;
    return new MetricQuery(
        question,
        strings(values.get("banks")),
        integers(values.get("years")),
        strings(values.get("metricCodes")),
        strings(values.get("metricNames")));
  }

  /** 只有目标银行、年度和指标均明确时，才执行精确查缺，避免把宽泛查询误判为缺失。 */
  public boolean isExact() {
    return !banks.isEmpty() && !years.isEmpty() && !metricCodes.isEmpty();
  }

  public String retrievalText() {
    return String.join(
            " ",
            List.of(
                question,
                String.join(" ", banks),
                years.toString(),
                String.join(" ", metricNames),
                String.join(" ", metricCodes)))
        .trim();
  }

  private static List<String> strings(Object value) {
    if (!(value instanceof Iterable<?> values)) return List.of();
    return java.util.stream.StreamSupport.stream(values.spliterator(), false)
        .filter(java.util.Objects::nonNull)
        .map(String::valueOf)
        .filter(item -> !item.isBlank())
        .toList();
  }

  private static List<Integer> integers(Object value) {
    if (!(value instanceof Iterable<?> values)) return List.of();
    java.util.ArrayList<Integer> result = new java.util.ArrayList<>();
    for (Object item : values) {
      try {
        result.add(
            item instanceof Number number
                ? number.intValue()
                : Integer.parseInt(String.valueOf(item)));
      } catch (NumberFormatException ignored) {
        // 非法年度不参与精确指标查缺。
      }
    }
    return List.copyOf(result);
  }
}
