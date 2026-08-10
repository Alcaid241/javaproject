/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.metric;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class MetricDictionary {

  private final List<BankMetricDefinition> definitions;
  private final Map<String, List<BankMetricDefinition>> aliasIndex;

  public MetricDictionary(ObjectMapper objectMapper) {
    this.definitions = load(objectMapper);
    this.aliasIndex = buildAliasIndex(definitions);
  }

  public List<BankMetricDefinition> definitions() {
    return definitions;
  }

  public List<BankMetricDefinition> findByAlias(String value) {
    if (value == null || value.isBlank()) return List.of();
    return aliasIndex.getOrDefault(normalize(value), List.of());
  }

  public Optional<BankMetricDefinition> findByCode(String code) {
    if (code == null) return Optional.empty();
    return definitions.stream().filter(item -> item.code().equalsIgnoreCase(code)).findFirst();
  }

  private List<BankMetricDefinition> load(ObjectMapper objectMapper) {
    ClassPathResource resource = new ClassPathResource("metrics/bank-metrics.json");
    try {
      List<BankMetricDefinition> loaded =
          objectMapper.readValue(resource.getInputStream(), new TypeReference<>() {});
      if (loaded.isEmpty()) throw new IllegalStateException("银行指标字典不能为空");
      return List.copyOf(loaded);
    } catch (IOException exception) {
      throw new IllegalStateException("无法加载银行指标字典", exception);
    }
  }

  private Map<String, List<BankMetricDefinition>> buildAliasIndex(
      List<BankMetricDefinition> metrics) {
    Map<String, List<BankMetricDefinition>> index = new LinkedHashMap<>();
    for (BankMetricDefinition metric : metrics) {
      addAlias(index, metric.canonicalName(), metric);
      addAlias(index, metric.code(), metric);
      metric.aliases().forEach(alias -> addAlias(index, alias, metric));
    }
    return Map.copyOf(index);
  }

  private void addAlias(
      Map<String, List<BankMetricDefinition>> index, String alias, BankMetricDefinition metric) {
    String key = normalize(alias);
    List<BankMetricDefinition> current = index.getOrDefault(key, List.of());
    if (current.stream().anyMatch(item -> item.code().equals(metric.code()))) return;
    java.util.ArrayList<BankMetricDefinition> updated = new java.util.ArrayList<>(current);
    updated.add(metric);
    index.put(key, List.copyOf(updated));
  }

  private String normalize(String value) {
    return value.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-—（）()/%％]", "");
  }
}
