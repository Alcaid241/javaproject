package com.javaai.langchain4j.knowledge.metric;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MetricQueryTest {
  @Test
  void buildsExactMetricQueryFromAtomicTaskInput() {
    MetricQuery query =
        MetricQuery.from(
            "上海银行2024年营业收入是多少",
            Map.of(
                "banks", List.of("上海银行"),
                "years", List.of(2024),
                "metricCodes", List.of("OPERATING_REVENUE"),
                "metricNames", List.of("营业收入")));

    assertTrue(query.isExact());
    assertTrue(query.retrievalText().contains("上海银行"));
    assertTrue(query.retrievalText().contains("2024"));
    assertTrue(query.retrievalText().contains("营业收入"));
  }

  @Test
  void rejectsBroadQueryWithoutAllExactDimensions() {
    MetricQuery query =
        MetricQuery.from("营业收入是多少", Map.of("metricCodes", List.of("OPERATING_REVENUE")));

    assertFalse(query.isExact());
  }
}
