/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.prompt;

import jakarta.annotation.PostConstruct;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class PromptGovernanceService {
  private static final Map<String, String> ACTIVE =
      Map.ofEntries(
          Map.entry("system.bank-agent-role", "professional-answer"),
          Map.entry("system.domain-boundary", "professional-answer"),
          Map.entry("system.evidence-policy", "professional-answer"),
          Map.entry("system.metric-evidence-adjudication", "professional-answer"),
          Map.entry("system.safety-policy", "professional-answer"),
          Map.entry("system.response-policy", "professional-answer"),
              Map.entry("system.final-answer-context", "professional-answer"),
          Map.entry("system.general-chat", "general-chat"),
	          Map.entry("perception.intent-classifier", "perception-funnel"),
          Map.entry("planning.task-planner", "atomic-planner"),
          Map.entry("memory.conversation-summary", "context-compression"));

  private static final Map<String, String> RESERVED =
      Map.of("execution.query-rewriter", "reflection-recommended-semantic-query-rewrite");

  private final PromptRegistry registry;

  public PromptGovernanceService(PromptRegistry registry) {
    this.registry = registry;
  }

  @PostConstruct
  public void validate() {
    Set<String> governed = new HashSet<>(ACTIVE.keySet());
    governed.addAll(RESERVED.keySet());
    Set<String> actual =
        new HashSet<>(registry.descriptors().stream().map(PromptDescriptor::id).toList());
    if (!governed.equals(actual)) {
      Set<String> missing = new HashSet<>(actual);
      missing.removeAll(governed);
      Set<String> unknown = new HashSet<>(governed);
      unknown.removeAll(actual);
      throw new IllegalStateException(
          "Prompt governance mismatch; ungoverned=" + missing + ", missing=" + unknown);
    }
  }

  public List<PromptGovernanceEntry> catalog() {
    Map<String, Long> counts = new HashMap<>();
    registry.usage().forEach(u -> counts.put(u.descriptor().id(), u.resolutionCount()));
    return registry.descriptors().stream()
        .map(
            d ->
                new PromptGovernanceEntry(
                    d,
                    ACTIVE.containsKey(d.id()) ? "ACTIVE" : "RESERVED",
                    ACTIVE.getOrDefault(d.id(), RESERVED.get(d.id())),
                    counts.getOrDefault(d.id(), 0L)))
        .toList();
  }
}
