package com.javaai.langchain4j.knowledge.llmwiki.prompt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Loads the pinned upstream Skill and the single application-owned extraction policy. */
@Component
public class LlmWikiPromptBundleLoader {
  static final String SKILL = "llm-wiki/upstream/wiki-ingest/SKILL.md";
  static final String CORE_SKILL = "llm-wiki/upstream/llm-wiki/SKILL.md";
  static final String INGEST_PROMPTS =
      "llm-wiki/upstream/wiki-ingest/references/ingest-prompts.md";
  static final String PAGE_INDEX = "llm-wiki/upstream/wiki-ingest/references/pageindex.md";
  static final String VERSION = "llm-wiki/upstream/VERSION";
  static final String REQUIREMENTS =
      "prompts/knowledge/llm-wiki/extraction-requirements.md";
  static final String METRIC_DICTIONARY = "metrics/bank-metrics.json";

  private volatile LlmWikiPromptBundle cached;

  public LlmWikiPromptBundle load() {
    LlmWikiPromptBundle current = cached;
    if (current != null) return current;
    synchronized (this) {
      if (cached == null) cached = loadBundle();
      return cached;
    }
  }

  private LlmWikiPromptBundle loadBundle() {
    String skill = requiredText(SKILL);
    String coreSkill = requiredText(CORE_SKILL);
    String prompts = requiredText(INGEST_PROMPTS);
    String pageIndex = requiredText(PAGE_INDEX);
    String requirementsPolicy = requiredText(REQUIREMENTS);
    String metricDictionary = requiredText(METRIC_DICTIONARY);
    String requirements = requirementsPolicy + """


        ## 银行指标字典（程序加载，唯一指标范围）

        ```json
        %s
        ```
        """.formatted(metricDictionary);
    Properties version = properties(VERSION);
    requireContains(skill, "name: wiki-ingest", SKILL);
    requireContains(skill, "## Content Trust Boundary", SKILL);
    requireContains(requirementsPolicy, "## 提取范围", REQUIREMENTS);
    requireContains(requirementsPolicy, "## 限制规则", REQUIREMENTS);
    requireContains(metricDictionary, "\"canonicalName\"", METRIC_DICTIONARY);
    requireContains(metricDictionary, "\"aliases\"", METRIC_DICTIONARY);
    return new LlmWikiPromptBundle(
        skill,
        coreSkill,
        prompts,
        pageIndex,
        requirements,
        required(version, "repository"),
        required(version, "commit"),
        required(version, "license"),
        sha256(skill + "\n" + coreSkill + "\n" + prompts + "\n" + pageIndex),
        sha256(requirementsPolicy + "\n" + metricDictionary));
  }

  private String requiredText(String path) {
    try (InputStream input = new ClassPathResource(path).getInputStream()) {
      String value = new String(input.readAllBytes(), StandardCharsets.UTF_8);
      if (value.isBlank()) throw new IllegalStateException("Empty LLM-Wiki resource: " + path);
      return value;
    } catch (IOException error) {
      throw new IllegalStateException("Cannot load LLM-Wiki resource: " + path, error);
    }
  }

  private Properties properties(String path) {
    Properties properties = new Properties();
    try (InputStream input = new ClassPathResource(path).getInputStream()) {
      properties.load(input);
      return properties;
    } catch (IOException error) {
      throw new IllegalStateException("Cannot load LLM-Wiki version metadata: " + path, error);
    }
  }

  private String required(Properties properties, String name) {
    String value = properties.getProperty(name);
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("Missing LLM-Wiki version property: " + name);
    }
    return value.trim();
  }

  private void requireContains(String content, String marker, String path) {
    if (!content.contains(marker)) {
      throw new IllegalStateException("Invalid LLM-Wiki resource " + path + ": missing " + marker);
    }
  }

  private String sha256(String content) {
    try {
      return HexFormat.of().formatHex(
          MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception error) {
      throw new IllegalStateException("Cannot hash LLM-Wiki prompt resources", error);
    }
  }
}
