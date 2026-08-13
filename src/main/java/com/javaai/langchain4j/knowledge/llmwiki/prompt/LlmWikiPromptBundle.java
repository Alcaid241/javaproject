package com.javaai.langchain4j.knowledge.llmwiki.prompt;

public record LlmWikiPromptBundle(
    String upstreamSkill,
    String upstreamCoreSkill,
    String upstreamIngestPrompts,
    String upstreamPageIndex,
    String extractionRequirements,
    String upstreamRepository,
    String upstreamCommit,
    String upstreamLicense,
    String skillHash,
    String requirementsHash) {}
