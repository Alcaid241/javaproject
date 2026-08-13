package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractionResponse;
import org.springframework.stereotype.Component;

@Component
public class LlmWikiExtractionResultParser {
  private final ObjectMapper json;

  public LlmWikiExtractionResultParser(ObjectMapper json) {
    this.json = json;
  }

  public LlmWikiExtractionResponse parse(String raw) {
    try {
      if (raw == null || raw.isBlank()) throw new IllegalArgumentException("LLM-Wiki抽取结果为空");
      String value = raw.trim();
      if (value.startsWith("```")) {
        value = value.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
      }
      LlmWikiExtractionResponse response = json.readValue(value, LlmWikiExtractionResponse.class);
      return response.facts() == null ? new LlmWikiExtractionResponse(java.util.List.of()) : response;
    } catch (Exception error) {
      throw new IllegalArgumentException("LLM-Wiki抽取结果不是合法JSON", error);
    }
  }
}
