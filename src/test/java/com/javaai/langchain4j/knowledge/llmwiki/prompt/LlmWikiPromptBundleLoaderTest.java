package com.javaai.langchain4j.knowledge.llmwiki.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LlmWikiPromptBundleLoaderTest {
  @Test
  void loadsPinnedUpstreamSkillAndSingleBusinessRequirementsFile() {
    LlmWikiPromptBundle bundle = new LlmWikiPromptBundleLoader().load();

    assertThat(bundle.upstreamSkill()).contains("name: wiki-ingest");
    assertThat(bundle.upstreamCoreSkill()).contains("name: llm-wiki");
    assertThat(bundle.upstreamIngestPrompts()).contains("Knowledge Extraction Frame");
    assertThat(bundle.upstreamPageIndex()).contains("PageIndex");
    assertThat(bundle.extractionRequirements()).contains("银行年报数据提取要求");
    assertThat(bundle.extractionRequirements())
        .contains("银行指标字典（程序加载，唯一指标范围）")
        .contains("\"canonicalName\": \"不良贷款率\"")
        .contains("\"aliases\": [\"不良率\", \"不良贷款比例\"")
        .contains("\"canonicalName\": \"科技人员占比\"");
    assertThat(bundle.upstreamRepository()).isEqualTo("https://github.com/Ar9av/obsidian-wiki");
    assertThat(bundle.upstreamCommit()).isEqualTo("b7c7b747a3abc3db5956517ea7729ee95618206a");
    assertThat(bundle.upstreamLicense()).isEqualTo("MIT");
    assertThat(bundle.skillHash()).matches("[0-9a-f]{64}");
    assertThat(bundle.requirementsHash()).matches("[0-9a-f]{64}");
  }

  @Test
  void cachesImmutableBundleForAProcessLifetime() {
    LlmWikiPromptBundleLoader loader = new LlmWikiPromptBundleLoader();
    assertThat(loader.load()).isSameAs(loader.load());
  }
}
