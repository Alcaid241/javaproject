/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.memory.store.RedisBackedChatMemoryStore;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ConversationHistorySearchService {
  private static final List<String> HISTORY_MARKERS =
      List.of("之前", "前面", "刚才", "上次", "此前", "那个", "那家", "提到过", "还记得");
  private final RedisBackedChatMemoryStore messages;
  private final WorkingContextStore contexts;
  private final int recentMessageCount;

  public ConversationHistorySearchService(
      RedisBackedChatMemoryStore messages,
      WorkingContextStore contexts,
      @Value("${memory.context.recent-turns:10}") int recentTurns) {
    this.messages = messages;
    this.contexts = contexts;
    this.recentMessageCount = Math.max(2, recentTurns * 2);
  }

  public List<MemoryHit> recoverIfNeeded(Long conversationId, Long userId, String question) {
    if (!referencesHistory(question)) return List.of();
    List<MemoryHit> hits = search(conversationId, question, 6);
    if (hits.isEmpty()) return hits;
    try {
      WorkingContext current =
          contexts
              .find(conversationId, userId)
              .orElse(
                  new WorkingContext(
                      conversationId,
                      userId,
                      null,
                      "",
                      List.of(),
                      List.of(),
                      0,
                      0,
                      LocalDateTime.now()));
      List<String> recovered = new ArrayList<>(current.recoveredMemories());
      hits.stream().map(hit -> hit.role() + "：" + hit.content()).forEach(recovered::add);
      List<String> unique = new ArrayList<>(new LinkedHashSet<>(recovered));
      if (unique.size() > 10) unique = unique.subList(unique.size() - 10, unique.size());
      contexts.save(
          new WorkingContext(
              conversationId,
              userId,
              current.summary(),
              current.historySummary(),
              current.pinnedFacts(),
              unique,
              current.estimatedTokens(),
              current.contextVersion() + 1,
              LocalDateTime.now()));
    } catch (RuntimeException ignored) {
      // The caller still injects these MongoDB hits into the current request when Redis is
      // unavailable.
    }
    return hits;
  }

  public List<MemoryHit> search(Long conversationId, String query, int limit) {
    List<ChatMessage> all = messages.getPersistentMessages(conversationId);
    int olderEnd = Math.max(0, all.size() - recentMessageCount);
    if (olderEnd == 0) return List.of();
    Set<String> terms = terms(query);
    List<MemoryHit> hits = new ArrayList<>();
    for (int index = 0; index < olderEnd; index++) {
      String content = content(all.get(index));
      if (content.isBlank()) continue;
      double score = score(content, terms);
      if (score > 0) hits.add(new MemoryHit(index, role(all.get(index)), content, score));
    }
    if (hits.isEmpty()) {
      int start = Math.max(0, olderEnd - Math.min(limit, 6));
      for (int index = start; index < olderEnd; index++) {
        String content = content(all.get(index));
        if (!content.isBlank()) hits.add(new MemoryHit(index, role(all.get(index)), content, 0.1));
      }
    }
    return hits.stream()
        .sorted(
            Comparator.comparingDouble(MemoryHit::score)
                .reversed()
                .thenComparing(MemoryHit::messageIndex, Comparator.reverseOrder()))
        .limit(Math.max(1, limit))
        .toList();
  }

  boolean referencesHistory(String question) {
    if (question == null) return false;
    return HISTORY_MARKERS.stream().anyMatch(question::contains);
  }

  private Set<String> terms(String query) {
    String normalized =
        query == null
            ? ""
            : query.toLowerCase(Locale.ROOT).replaceAll("[，。！？、,.!?：:；;（）()\\s]", "");
    for (String marker : HISTORY_MARKERS) normalized = normalized.replace(marker, "");
    Set<String> values = new LinkedHashSet<>();
    for (int size = Math.min(6, normalized.length()); size >= 2; size--) {
      for (int index = 0; index + size <= normalized.length(); index++) {
        values.add(normalized.substring(index, index + size));
      }
    }
    return values;
  }

  private double score(String content, Set<String> terms) {
    String normalized = content.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    return terms.stream().filter(normalized::contains).mapToInt(String::length).sum();
  }

  private String content(ChatMessage message) {
    if (message instanceof UserMessage user && user.hasSingleText()) return user.singleText();
    if (message instanceof AiMessage ai && ai.text() != null) return ai.text();
    return "";
  }

  private String role(ChatMessage message) {
    return message instanceof UserMessage
        ? "USER"
        : message instanceof AiMessage ? "ASSISTANT" : "OTHER";
  }
}
