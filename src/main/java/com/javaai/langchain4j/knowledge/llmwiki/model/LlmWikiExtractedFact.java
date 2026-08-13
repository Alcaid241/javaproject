package com.javaai.langchain4j.knowledge.llmwiki.model;

public record LlmWikiExtractedFact(
    String bank,
    Integer reportYear,
    String metricCode,
    String canonicalName,
    String metricName,
    String scope,
    String value,
    String unit,
    Integer page,
    String evidence,
    String status) {}
