/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill.builtin;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.planning.*;
import com.javaai.langchain4j.agent.skill.*;
import com.javaai.langchain4j.knowledge.dto.BankMetricPoint;
import com.javaai.langchain4j.knowledge.repository.BankMetricSeriesRepository;
import com.javaai.langchain4j.mcp.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** DB read -> MCP calculation -> AI-ready evidence summary as one reusable Skill. */
@Component
public class AverageGrowthRateWorkflowSkill implements AgentSkill {
  private final BankMetricSeriesRepository metrics;
  private final McpToolClient tools;
  private final ObjectMapper json;

  public AverageGrowthRateWorkflowSkill(
      BankMetricSeriesRepository metrics,
      McpToolClient tools,
      ObjectMapper json) {
    this.metrics = metrics;
    this.tools = tools;
    this.json = json;
  }

  public String id() {
    return "finance.average-growth.workflow";
  }

  public String version() {
    return "1.0.0";
  }

  public String description() {
    return "Read standardized bank metrics and calculate comparable growth rates";
  }

  public TaskType taskType() {
    return TaskType.BANK_COMPARE;
  }

  @Override
  public SkillManifest manifest() {
    return new SkillManifest(
        id(),
        version(),
        description(),
        List.of("average growth rate", "multi-year metric comparison", "bank trend comparison"),
        List.of(
            "read_metric_series_from_neo4j", "validate_comparable_series",
            "call_mcp_financial_calculator", "build_evidence_backed_summary"),
        List.of("finance.calculate"),
        Map.of("required", List.of("banks", "years", "metricCodes")),
        Map.of("required", List.of("comparisons", "workflowTrace", "evidence")));
  }

  public SkillResult execute(AtomicTask task, SkillContext context) {
    List<Map<String, Object>> trace = new ArrayList<>();
    long started = System.nanoTime();
    List<BankMetricPoint> points =
        metrics.find(
            context.userId(),
            strings(task.input().get("banks")),
            integers(task.input().get("years")),
            strings(task.input().get("metricCodes")));
    trace.add(stage("database_read", started, Map.of("rowCount", points.size())));
    if (points.isEmpty()) return SkillResult.failure("No structured metric series found", false);
    Map<String, List<BankMetricPoint>> grouped =
        points.stream()
            .collect(
                Collectors.groupingBy(
                    p -> p.bank() + "|" + p.metricCode(), LinkedHashMap::new, Collectors.toList()));
    List<Map<String, Object>> comparisons = new ArrayList<>();
    List<String> evidence = new ArrayList<>();
    for (var entry : grouped.entrySet()) {
      List<BankMetricPoint> values =
          entry.getValue().stream()
              .collect(Collectors.toMap(BankMetricPoint::year, p -> p, (a, b) -> a, TreeMap::new))
              .values()
              .stream()
              .toList();
      if (values.size() < 2) continue;
      long toolStarted = System.nanoTime();
      List<Map<String, Object>> payload =
          values.stream()
              .map(p -> Map.<String, Object>of("year", p.year(), "value", p.value()))
              .toList();
      McpToolResult calculated =
          tools.call(
              "finance.calculate",
              new McpToolRequest(
                  "average growth rate",
                  "neo4j.metric-values",
                  values.size(),
                  Map.of("operation", "average_growth_rate", "series", payload)));
      trace.add(
          stage(
              "mcp:finance.calculate",
              toolStarted,
              Map.of("series", entry.getKey(), "success", calculated.success())));
      if (!calculated.success()) continue;
      Map<String, Object> output;
      try {
        output = json.readValue(calculated.content(), new TypeReference<>() {});
      } catch (Exception error) {
        return SkillResult.failure("Invalid MCP calculation response", false);
      }
      Map<String, Object> item = new LinkedHashMap<>();
      BankMetricPoint first = values.get(0);
      item.put("bank", first.bank());
      item.put("metricCode", first.metricCode());
      item.put("metricName", first.metricName());
      item.put("unit", first.unit());
      item.put("years", values.stream().map(BankMetricPoint::year).toList());
      item.put("values", values.stream().map(BankMetricPoint::value).toList());
      item.put("averageGrowthRate", output.get("result"));
      item.put("calculation", output);
      comparisons.add(item);
      values.forEach(
          p ->
              evidence.add(
                  p.documentName()
                      + " | "
                      + p.year()
                      + " | "
                      + p.metricName()
                      + "="
                      + p.value()
                      + p.unit()
                      + " | "
                      + p.evidence()));
    }
    if (comparisons.isEmpty())
      return SkillResult.failure("No series has two comparable periods", false);
    trace.add(stage("summary_ready", started, Map.of("comparisonCount", comparisons.size())));
    return SkillResult.success(
        "Calculated average year-over-year growth for " + comparisons.size() + " comparable series",
        Map.of(
            "comparisons",
            comparisons,
            "workflowTrace",
            trace,
            "calculationMethod",
            "arithmetic mean of YoY rates"),
        evidence.stream().filter(v -> !v.isBlank()).distinct().limit(30).toList());
  }

  private Map<String, Object> stage(String name, long started, Map<String, Object> details) {
    return Map.of(
        "stage",
        name,
        "durationMs",
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
        "details",
        details);
  }

  private List<String> strings(Object value) {
    return value instanceof List<?> l
        ? l.stream()
            .filter(Objects::nonNull)
            .map(String::valueOf)
            .filter(v -> !v.isBlank())
            .toList()
        : List.of();
  }

  private List<Integer> integers(Object value) {
    return value instanceof List<?> l
        ? l.stream()
            .filter(Number.class::isInstance)
            .map(Number.class::cast)
            .map(Number::intValue)
            .toList()
        : List.of();
  }
}
