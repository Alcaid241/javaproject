package com.javaai.langchain4j.agent.perception;

import java.util.List;

public record SlotResolution(
    SlotOperation operation, SlotSource source, List<String> values, String evidence) {
  public SlotResolution {
    operation = operation == null ? SlotOperation.UNRESOLVED : operation;
    source = source == null ? SlotSource.NONE : source;
    values = values == null ? List.of() : List.copyOf(values);
    evidence = evidence == null ? "" : evidence;
  }
}
