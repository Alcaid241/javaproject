/** 文件职责：定义或实现可被 Agent/MCP 调用的工具能力。 */
package com.javaai.langchain4j.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.contract.ToolDescriptor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Deterministic financial calculations exposed only through the MCP tool boundary. */
@Component
public class FinancialCalculatorMcpTool implements SimpleMcpTool {
  private final ObjectMapper json;

  public FinancialCalculatorMcpTool(ObjectMapper json) {
    this.json = json;
  }

  public String name() {
    return "finance.calculate";
  }

  public String description() {
    return "Deterministic financial series calculations";
  }

  @Override
  public ToolDescriptor descriptor() {
    return new ToolDescriptor(
        name(),
        "1.0.0",
        "finance",
        description(),
        Map.of(
            "type",
            "object",
            "required",
            List.of("operation", "series"),
            "properties",
            Map.of(
                "operation",
                Map.of("enum", List.of("average_growth_rate")),
                "series",
                Map.of("type", "array", "minItems", 2))),
        Map.of("type", "object", "required", List.of("result", "periodRates")),
        true);
  }

  public McpToolResult call(McpToolRequest request) {
    try {
      String operation = String.valueOf(request.arguments().get("operation"));
      if (!"average_growth_rate".equals(operation))
        return McpToolResult.fail(name(), "Unsupported operation: " + operation);
      List<SeriesPoint> series = points(request.arguments().get("series"));
      if (series.size() < 2)
        return McpToolResult.fail(name(), "At least two numeric periods are required");
      if (series.size() > 100)
        return McpToolResult.fail(name(), "Series exceeds the 100-period safety limit");
      series.sort(java.util.Comparator.comparingInt(SeriesPoint::year));
      List<Map<String, Object>> rates = new ArrayList<>();
      double total = 0;
      for (int i = 1; i < series.size(); i++) {
        SeriesPoint previous = series.get(i - 1), current = series.get(i);
        if (previous.year() == current.year())
          return McpToolResult.fail(name(), "Duplicate periods are not allowed");
        if (previous.value() == 0)
          return McpToolResult.fail(name(), "Growth rate is undefined for zero base");
        double rate = (current.value() - previous.value()) / Math.abs(previous.value());
        total += rate;
        rates.add(Map.of("fromYear", previous.year(), "toYear", current.year(), "rate", rate));
      }
      Map<String, Object> output = new LinkedHashMap<>();
      output.put("method", "arithmetic_mean_of_year_over_year_rates");
      output.put("result", total / rates.size());
      output.put("periodRates", rates);
      output.put("periodCount", rates.size());
      return McpToolResult.ok(name(), json.writeValueAsString(output));
    } catch (Exception error) {
      return McpToolResult.fail(name(), "Invalid calculation input: " + error.getMessage());
    }
  }

  private List<SeriesPoint> points(Object value) {
    if (!(value instanceof List<?> list)) return new ArrayList<>();
    List<SeriesPoint> points = new ArrayList<>();
    for (Object item : list) {
      if (!(item instanceof Map<?, ?> map)) continue;
      Object year = map.get("year"), number = map.get("value");
      if (year instanceof Number y
          && number instanceof Number n
          && Double.isFinite(n.doubleValue()))
        points.add(new SeriesPoint(y.intValue(), n.doubleValue()));
    }
    return points;
  }

  private record SeriesPoint(int year, double value) {}
}
