package com.javaai.langchain4j.knowledge.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.javaai.langchain4j.knowledge.model.KnowledgeVectorSegment;
import org.junit.jupiter.api.Test;

class KnowledgeVectorRecordFactoryTest {
  @Test
  void doesNotDuplicatePineconeRecordIdInMetadata() {
    var record =
        new KnowledgeVectorRecordFactory()
            .create(new KnowledgeVectorSegment("vector-id", "正文", "原文证据", "年度报告"));

    assertThat(record.metadata().containsKey("id")).isFalse();
    assertThat(record.metadata().getString("source")).isEqualTo("原文证据");
    assertThat(record.metadata().getString("document_name")).isEqualTo("年度报告");
  }
}
