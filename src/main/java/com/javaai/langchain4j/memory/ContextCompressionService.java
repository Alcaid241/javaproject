/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.agent.assistant.ContextCompressionAssistant;
import com.javaai.langchain4j.memory.store.RedisBackedChatMemoryStore;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageSerializer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ContextCompressionService {
  private static final Logger log = LoggerFactory.getLogger(ContextCompressionService.class);
  private final ExecutorService executor;
  private final ExecutorService modelExecutor;
  private final RedisBackedChatMemoryStore messages;
  private final WorkingContextStore contexts;
  private final ContextBudgetManager budget;
  private final ContextCompressionAssistant assistant;
  private final RedisConversationLock lock;
  private final int recentMessageCount;
  private final long timeoutSeconds;
  private final Duration lockTtl;
  private final com.javaai.langchain4j.prompt.PromptRegistry prompts;

  @org.springframework.beans.factory.annotation.Autowired
  public ContextCompressionService(
      @Qualifier("contextCompressionExecutor") ExecutorService executor,
      @Qualifier("contextCompressionModelExecutor") ExecutorService modelExecutor,
      RedisBackedChatMemoryStore messages,
      WorkingContextStore contexts,
      ContextBudgetManager budget,
      ContextCompressionAssistant assistant,
      RedisConversationLock lock,
      @Value("${memory.context.recent-turns:10}") int recentTurns,
      @Value("${memory.context.compression-timeout-seconds:30}") long timeoutSeconds,
      @Value("${memory.context.lock-ttl:2m}") Duration lockTtl,
      com.javaai.langchain4j.prompt.PromptRegistry prompts) {
    this.executor = executor;
    this.modelExecutor = modelExecutor;
    this.messages = messages;
    this.contexts = contexts;
    this.budget = budget;
    this.assistant = assistant;
    this.lock = lock;
    this.recentMessageCount = Math.max(2, recentTurns * 2);
    this.timeoutSeconds = Math.max(5, timeoutSeconds);
    this.lockTtl = lockTtl;
    this.prompts = prompts;
  }

  public ContextCompressionService(
      ExecutorService executor,
      ExecutorService modelExecutor,
      RedisBackedChatMemoryStore messages,
      WorkingContextStore contexts,
      ContextBudgetManager budget,
      ContextCompressionAssistant assistant,
      RedisConversationLock lock,
      int recentTurns,
      long timeoutSeconds,
      Duration lockTtl) {
    this(
        executor,
        modelExecutor,
        messages,
        contexts,
        budget,
        assistant,
        lock,
        recentTurns,
        timeoutSeconds,
        lockTtl,
        null);
  }

  public void schedule(Long conversationId, Long userId) {
    try {
      executor.execute(() -> compressIfNeeded(conversationId, userId));
    } catch (RejectedExecutionException error) {
      log.warn("上下文压缩队列已满，本轮跳过: conversationId={}", conversationId);
    }
  }

  public boolean compressIfNeeded(Long conversationId, Long userId) {
    String token;
    try {
      token = lock.tryAcquire(userId, conversationId, lockTtl);
    } catch (RuntimeException error) {
      log.warn("无法取得上下文压缩锁: conversationId={}, reason={}", conversationId, error.getMessage());
      return false;
    }
    if (token == null) return false;
    try {
      WorkingContext current = contexts.find(conversationId, userId).orElse(null);
      List<ChatMessage> active = messages.getPersistentMessages(conversationId);
      int alreadyCompressed =
          Math.min(
              current == null ? 0 : current.compressedMessageCount(),
              Math.max(0, active.size() - recentMessageCount));
      List<ChatMessage> uncompressed = active.subList(alreadyCompressed, active.size());
      String prior = current == null ? "" : current.historySummary();
      String completeContext =
          (prior.isBlank() ? "" : "已有摘要：" + prior + "\n")
              + ChatMessageSerializer.messagesToJson(uncompressed);
      if (!budget.shouldCompress(completeContext)
          || uncompressed.size() <= recentMessageCount) return false;
      int compressedThrough = active.size() - recentMessageCount;
      List<ChatMessage> older = active.subList(alreadyCompressed, compressedThrough);
      String input =
          (prior.isBlank() ? "" : "已有摘要：" + prior + "\n")
              + "待压缩早期对话："
              + ChatMessageSerializer.messagesToJson(older);
      String compressionPrompt = prompts == null ? "" : prompts.get("memory.conversation-summary");
      Future<String> future =
          modelExecutor.submit(
              () ->
                  prompts == null
                      ? assistant.compress(input)
                      : assistant.compress(compressionPrompt, input));
      String compressed;
      try {
        compressed = future.get(timeoutSeconds, TimeUnit.SECONDS);
      } catch (TimeoutException timeout) {
        future.cancel(true);
        throw timeout;
      }
      if (compressed == null || compressed.isBlank()) return false;
      if (current == null) {
        current =
            new WorkingContext(
                conversationId,
                userId,
                null,
                "",
                List.of(),
                List.of(),
                0,
                0,
                0,
                LocalDateTime.now());
      }
      int tokens =
          budget.estimateTokens(compressed)
              + budget.estimateTokens(
                  ChatMessageSerializer.messagesToJson(
                      active.subList(active.size() - recentMessageCount, active.size())));
      contexts.save(
          new WorkingContext(
              conversationId,
              userId,
              current.summary(),
              compressed,
              current.pinnedFacts(),
              current.recoveredMemories(),
              compressedThrough,
              tokens,
              current.contextVersion() + 1,
              LocalDateTime.now()));
      messages.compactToRecent(conversationId, recentMessageCount);
      log.info(
          "上下文感知压缩完成: conversationId={}, originalMessages={}, retainedMessages={}, tokens={}",
          conversationId,
          active.size(),
          recentMessageCount,
          tokens);
      return true;
    } catch (Exception error) {
      log.warn("上下文感知压缩失败: conversationId={}, reason={}", conversationId, error.getMessage());
      return false;
    } finally {
      try {
        lock.release(userId, conversationId, token);
      } catch (RuntimeException ignored) {
      }
    }
  }
}
