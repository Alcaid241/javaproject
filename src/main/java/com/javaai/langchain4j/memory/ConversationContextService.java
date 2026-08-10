/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.memory.store.RedisBackedChatMemoryStore;
import com.javaai.langchain4j.agent.orchestrator.AgentExecutionResult;
import com.javaai.langchain4j.agent.perception.PerceptionResult;
import com.javaai.langchain4j.agent.planning.ExecutionPlan;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import java.time.LocalDateTime;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 为 Agent 维护可控大小的会话工作上下文。
 *
 * <p>Redis 中保存压缩后的工作摘要，MongoDB 保留完整原始消息。Redis 不可用时服务会降级， 不因短期上下文故障阻断主对话流程。
 */
@Service
public class ConversationContextService {
  private static final Logger log = LoggerFactory.getLogger(ConversationContextService.class);
  private final WorkingContextStore contextStore;
  private final TaskSummaryService summaries;
  private final ContextBudgetManager budget;
  private final RedisBackedChatMemoryStore chatMemoryStore;
  private final ConversationHistorySearchService historySearch;

  public ConversationContextService(
      WorkingContextStore contextStore,
      TaskSummaryService summaries,
      ContextBudgetManager budget,
      RedisBackedChatMemoryStore chatMemoryStore,
      ConversationHistorySearchService historySearch) {
    this.contextStore = contextStore;
    this.summaries = summaries;
    this.budget = budget;
    this.chatMemoryStore = chatMemoryStore;
    this.historySearch = historySearch;
  }

  public Optional<ConversationSummary> find(Long conversationId, Long userId) {
    try {
      return contextStore.find(conversationId, userId).map(WorkingContext::summary);
    } catch (RuntimeException error) {
      log.warn(
          "Redis工作上下文不可用，当前请求继续使用MongoDB原始消息: conversationId={}, reason={}",
          conversationId,
          error.getMessage());
      return Optional.empty();
    }
  }

  public String contextFor(Long conversationId, Long userId) {
    return render(contextStoreSafe(conversationId, userId).orElse(null));
  }

  public String contextFor(Long conversationId, Long userId, String currentQuestion) {
    java.util.List<MemoryHit> recovered =
        historySearch.recoverIfNeeded(conversationId, userId, currentQuestion);
    String context = contextFor(conversationId, userId);
    if (recovered.isEmpty()) return context;
    return context
        + "\n本轮从MongoDB恢复的原始历史："
        + recovered.stream().map(hit -> hit.role() + "：" + hit.content()).toList();
  }

  public void recordTurn(
      Long conversationId,
      Long userId,
      String goal,
      PerceptionResult perception,
      MetricNormalizationResult metrics,
      ExecutionPlan plan,
      AgentExecutionResult execution) {
    ConversationSummary merged =
        summaries.merge(
            find(conversationId, userId).orElse(null),
            conversationId,
            userId,
            goal,
            perception,
            metrics,
            plan,
            execution);
    try {
      WorkingContext previous = contextStore.find(conversationId, userId).orElse(null);
      contextStore.save(
          new WorkingContext(
              conversationId,
              userId,
              merged,
              previous == null ? "" : previous.historySummary(),
              previous == null ? java.util.List.of() : previous.pinnedFacts(),
              previous == null ? java.util.List.of() : previous.recoveredMemories(),
              previous == null ? 0 : previous.compressedMessageCount(),
              merged.estimatedTokens(),
              previous == null ? 1 : previous.contextVersion() + 1,
              LocalDateTime.now()));
    } catch (RuntimeException error) {
      log.warn(
          "Redis工作上下文更新失败，完整消息已由MongoDB保留: conversationId={}, reason={}",
          conversationId,
          error.getMessage());
    }
  }

  private Optional<WorkingContext> contextStoreSafe(Long conversationId, Long userId) {
    try {
      return contextStore.find(conversationId, userId);
    } catch (RuntimeException error) {
      return Optional.empty();
    }
  }

  private String render(WorkingContext context) {
    if (context == null) return "当前没有已保存的任务上下文。";
    StringBuilder value = new StringBuilder();
    if (!context.historySummary().isBlank())
      value.append("历史对话摘要：").append(context.historySummary()).append('\n');
    value.append(summaries.render(context.summary()));
    if (!context.pinnedFacts().isEmpty()) value.append("\n不可丢失事实：").append(context.pinnedFacts());
    if (!context.recoveredMemories().isEmpty())
      value.append("\n历史恢复记忆：").append(context.recoveredMemories());
    return value.toString();
  }

  public void clear(Long conversationId, Long userId) {
    find(conversationId, userId); // ownership is checked by the controller.
    try {
      contextStore.delete(conversationId, userId);
    } catch (RuntimeException error) {
      log.warn("Redis工作上下文删除失败: conversationId={}, reason={}", conversationId, error.getMessage());
    }
    chatMemoryStore.deleteMessages(conversationId);
  }

}
