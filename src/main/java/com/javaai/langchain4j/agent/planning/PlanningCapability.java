package com.javaai.langchain4j.agent.planning;

import java.util.List;

/** Planner-facing execution semantics; independent from business-specific intents. */
public record PlanningCapability(
    TaskType taskType,
    String skillId,
    boolean batchable,
    boolean producesNewInformation,
    boolean passThrough,
    int relativeCost,
    List<String> batchKeys,
    List<String> implicitChecks) {

  public PlanningCapability {
    batchKeys = batchKeys == null ? List.of() : List.copyOf(batchKeys);
    implicitChecks = implicitChecks == null ? List.of() : List.copyOf(implicitChecks);
  }
}
