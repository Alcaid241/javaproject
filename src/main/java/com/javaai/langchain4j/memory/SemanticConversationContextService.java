package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.memory.store.RedisBackedChatMemoryStore;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageSerializer;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Builds the bounded, complete conversation context consumed by semantic perception. */
@Service
public class SemanticConversationContextService {
  private final ConversationContextService summaries;
  private final RedisBackedChatMemoryStore messages;
  private final int recentMessageCount;

  public SemanticConversationContextService(
      ConversationContextService summaries,
      RedisBackedChatMemoryStore messages,
      @Value("${memory.context.recent-turns:10}") int recentTurns) {
    this.summaries = summaries;
    this.messages = messages;
    this.recentMessageCount = Math.max(2, recentTurns * 2);
  }

  public SemanticConversationContext get(Long conversationId, Long userId) {
    List<ChatMessage> active = messages.getMessages(conversationId);
    List<ChatMessage> recent =
        active.size() <= recentMessageCount
            ? active
            : active.subList(active.size() - recentMessageCount, active.size());
    return new SemanticConversationContext(
        summaries.contextFor(conversationId, userId),
        ChatMessageSerializer.messagesToJson(List.copyOf(recent)));
  }
}
