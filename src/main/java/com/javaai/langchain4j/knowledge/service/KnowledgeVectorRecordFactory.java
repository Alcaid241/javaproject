/** 文件职责：把四字段知识向量模型转换为 LangChain4j TextSegment。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.KnowledgeVectorSegment;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 统一新入库与历史迁移写入 Pinecone 时使用的 metadata 结构。 */
@Component
public class KnowledgeVectorRecordFactory {

  public TextSegment create(KnowledgeVectorSegment segment) {
    Metadata metadata =
        Metadata.from(Map.of("source", segment.source(), "document_name", segment.documentName()));
    return TextSegment.from(segment.text(), metadata);
  }
}
