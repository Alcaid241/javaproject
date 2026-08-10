package com.javaai.langchain4j.agent.perception;

public enum SlotSource {
  CURRENT_MESSAGE,
  RECENT_TURN,
  WORKING_CONTEXT,
  DICTIONARY_NORMALIZATION,
  MODEL_INFERENCE,
  NONE
}
