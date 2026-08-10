/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.knowledge.retriever;

import com.javaai.langchain4j.conversation.service.ConversationService;
import com.javaai.langchain4j.knowledge.dto.GraphEvidence;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphQueryService;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class Neo4jKnowledgeContentRetriever implements ContentRetriever {

  private static final Logger log = LoggerFactory.getLogger(Neo4jKnowledgeContentRetriever.class);

  private final KnowledgeGraphQueryService graphQueryService;
  private final ConversationService conversationService;

  public Neo4jKnowledgeContentRetriever(
      KnowledgeGraphQueryService graphQueryService, ConversationService conversationService) {
    this.graphQueryService = graphQueryService;
    this.conversationService = conversationService;
  }

  @Override
  public List<Content> retrieve(Query query) {
    Long conversationId = conversationId(query);
    if (conversationId == null) {
      log.warn("图谱检索缺少会话 ID，跳过 Neo4j 查询");
      return List.of();
    }

    try {
      Long userId = conversationService.getRequiredUserId(conversationId);
      List<GraphEvidence> evidence = graphQueryService.search(userId, query.text(), 6);
      log.info(
          "Neo4j 图谱检索完成: conversationId={}, userId={}, evidenceCount={}",
          conversationId,
          userId,
          evidence.size());
      return evidence.stream().map(GraphEvidence::toContextText).map(Content::from).toList();
    } catch (Exception exception) {
      log.error(
          "Neo4j 图谱检索失败: conversationId={}, question={}", conversationId, query.text(), exception);
      return List.of();
    }
  }

  private Long conversationId(Query query) {
    if (query == null || query.metadata() == null) {
      return null;
    }
    Object memoryId = query.metadata().chatMemoryId();
    if (memoryId instanceof Number number) {
      return number.longValue();
    }
    if (memoryId == null) {
      return null;
    }
    try {
      return Long.valueOf(String.valueOf(memoryId));
    } catch (NumberFormatException exception) {
      return null;
    }
  }
}
