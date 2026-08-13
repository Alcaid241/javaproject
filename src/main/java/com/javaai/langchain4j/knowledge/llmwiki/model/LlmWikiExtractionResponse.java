package com.javaai.langchain4j.knowledge.llmwiki.model;

import java.util.List;

public record LlmWikiExtractionResponse(List<LlmWikiExtractedFact> facts) {}
