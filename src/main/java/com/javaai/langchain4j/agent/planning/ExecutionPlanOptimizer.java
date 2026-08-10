package com.javaai.langchain4j.agent.planning;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Generic compiler pass that minimizes capability calls without inspecting business intents. */
@Component
public class ExecutionPlanOptimizer {
  private final PlanningCapabilityCatalog capabilities;

  public ExecutionPlanOptimizer(PlanningCapabilityCatalog capabilities) {
    this.capabilities = capabilities;
  }

  public ExecutionPlan optimize(ExecutionPlan plan) {
    if (plan == null || plan.steps() == null || plan.steps().isEmpty()) return plan;

    Map<String, String> aliases = new LinkedHashMap<>();
    List<AtomicTask> material = new ArrayList<>();
    for (AtomicTask original : plan.steps()) {
      List<String> dependencies = resolve(original.dependencies(), aliases);
      PlanningCapability capability = capabilities.capability(original.type());
      if (original.type() == TaskType.ANSWER_GENERATE
          || (capability.passThrough() && dependencies.size() <= 1)) {
        aliases.put(original.id(), dependencies.isEmpty() ? "" : dependencies.get(dependencies.size() - 1));
        continue;
      }

      AtomicTask candidate = copy(original, original.id(), original.input(), dependencies);
      int mergeIndex = compatibleIndex(material, candidate, capability);
      if (mergeIndex >= 0) {
        AtomicTask existing = material.get(mergeIndex);
        Map<String, Object> mergedInput = mergeInputs(existing.input(), candidate.input());
        if (mergedInput != null) {
          material.set(
              mergeIndex,
              copy(
                  existing,
                  existing.id(),
                  mergedInput,
                  distinct(existing.dependencies(), candidate.dependencies())));
          aliases.put(candidate.id(), existing.id());
          continue;
        }
      }
      material.add(candidate);
      aliases.put(candidate.id(), candidate.id());
    }

    Map<String, String> ids = new LinkedHashMap<>();
    for (int index = 0; index < material.size(); index++) {
      ids.put(material.get(index).id(), "step-" + (index + 1));
    }
    List<AtomicTask> normalized = new ArrayList<>();
    for (AtomicTask task : material) {
      List<String> dependencies =
          resolve(task.dependencies(), aliases).stream()
              .map(id -> ids.getOrDefault(id, id))
              .filter(id -> !id.isBlank())
              .distinct()
              .toList();
      normalized.add(copy(task, ids.get(task.id()), task.input(), dependencies));
    }
    return new ExecutionPlan(
        plan.planId(),
        plan.userGoal(),
        normalized,
        plan.generatedBy(),
        plan.createdAt() == null ? LocalDateTime.now() : plan.createdAt());
  }

  private int compatibleIndex(
      List<AtomicTask> tasks, AtomicTask candidate, PlanningCapability capability) {
    if (!capability.batchable()) return -1;
    for (int index = 0; index < tasks.size(); index++) {
      AtomicTask existing = tasks.get(index);
      if (existing.type() == candidate.type()
          && existing.skillId().equals(candidate.skillId())
          && existing.dependencies().equals(candidate.dependencies())) return index;
    }
    return -1;
  }

  private Map<String, Object> mergeInputs(Map<String, Object> left, Map<String, Object> right) {
    Map<String, Object> merged = new LinkedHashMap<>(left == null ? Map.of() : left);
    for (Map.Entry<String, Object> entry : (right == null ? Map.<String, Object>of() : right).entrySet()) {
      Object current = merged.get(entry.getKey());
      Object incoming = entry.getValue();
      if (current == null) {
        merged.put(entry.getKey(), incoming);
      } else if (current instanceof Collection<?> a && incoming instanceof Collection<?> b) {
        LinkedHashSet<Object> values = new LinkedHashSet<>(a);
        values.addAll(b);
        merged.put(entry.getKey(), List.copyOf(values));
      } else if (!current.equals(incoming)) {
        return null;
      }
    }
    return Map.copyOf(merged);
  }

  private List<String> resolve(List<String> dependencies, Map<String, String> aliases) {
    if (dependencies == null) return List.of();
    return dependencies.stream()
        .map(id -> {
          String resolved = id;
          while (aliases.containsKey(resolved) && !aliases.get(resolved).equals(resolved)) {
            resolved = aliases.get(resolved);
            if (resolved.isBlank()) break;
          }
          return resolved;
        })
        .filter(id -> !id.isBlank())
        .distinct()
        .toList();
  }

  private List<String> distinct(List<String> left, List<String> right) {
    LinkedHashSet<String> values = new LinkedHashSet<>(left);
    values.addAll(right);
    return List.copyOf(values);
  }

  private AtomicTask copy(
      AtomicTask source, String id, Map<String, Object> input, List<String> dependencies) {
    return new AtomicTask(
        id,
        source.type(),
        source.description(),
        input,
        dependencies,
        source.skillId(),
        source.maxRetries(),
        source.required(),
        source.acceptanceCriteria(),
        source.status());
  }
}
