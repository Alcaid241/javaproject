package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class LlmWikiExtractionResultParserTest {
  @Test
  void parsesJsonFenceWithoutAcceptingNarrativeOutput() {
    var result = new LlmWikiExtractionResultParser(new ObjectMapper()).parse(
        """
        ```json
        {"facts":[{"bank":"某银行","reportYear":2024,"metricName":"营业收入",
        "scope":"集团","value":"100","unit":"亿元","page":3,
        "evidence":"营业收入100亿元","status":"EXTRACTED"}]}
        ```
        """);
    assertThat(result.facts()).hasSize(1);
    assertThat(result.facts().get(0).metricName()).isEqualTo("营业收入");
  }
}
