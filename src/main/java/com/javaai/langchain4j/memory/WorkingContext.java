/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.contract.VersionedContract;
import java.time.LocalDateTime;
import java.util.List;

/** Redis-resident model working memory. MongoDB remains the immutable history source. */
public record WorkingContext(
    Long conversationId,
    Long userId,
    ConversationSummary summary,
    String historySummary,
    List<String> pinnedFacts,
    List<String> recoveredMemories,
    int compressedMessageCount,
    int estimatedTokens,
    long contextVersion,
    LocalDateTime updatedAt)
    implements VersionedContract {
  public WorkingContext {
    if (conversationId == null || userId == null) {
      throw new IllegalArgumentException("conversationId和userId不能为空");
    }
    pinnedFacts = pinnedFacts == null ? List.of() : List.copyOf(pinnedFacts);
    recoveredMemories = recoveredMemories == null ? List.of() : List.copyOf(recoveredMemories);
    historySummary = historySummary == null ? "" : historySummary.trim();
    compressedMessageCount = Math.max(0, compressedMessageCount);
    estimatedTokens = Math.max(0, estimatedTokens);
    contextVersion = Math.max(0, contextVersion);
    updatedAt = updatedAt == null ? LocalDateTime.now() : updatedAt;
  }

  public WorkingContext(
      Long conversationId,
      Long userId,
      ConversationSummary summary,
      List<String> pinnedFacts,
      List<String> recoveredMemories,
      int estimatedTokens,
      long contextVersion,
      LocalDateTime updatedAt) {
    this(
        conversationId,
        userId,
        summary,
        "",
        pinnedFacts,
        recoveredMemories,
        0,
        estimatedTokens,
        contextVersion,
        updatedAt);
  }

  public WorkingContext(
      Long conversationId,
      Long userId,
      ConversationSummary summary,
      String historySummary,
      List<String> pinnedFacts,
      List<String> recoveredMemories,
      int estimatedTokens,
      long contextVersion,
      LocalDateTime updatedAt) {
    this(
        conversationId,
        userId,
        summary,
        historySummary,
        pinnedFacts,
        recoveredMemories,
        0,
        estimatedTokens,
        contextVersion,
        updatedAt);
  }
}
