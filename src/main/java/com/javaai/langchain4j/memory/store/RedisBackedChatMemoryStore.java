/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.memory.store;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Model-facing hot memory. Reads Redis first and rebuilds it from MongoDB on a miss; writes are
 * persisted to MongoDB before the Redis cache is updated.
 */
@Primary
@Component
public class RedisBackedChatMemoryStore implements ChatMemoryStore {
  private static final Logger log = LoggerFactory.getLogger(RedisBackedChatMemoryStore.class);
  private final MongoChatMemoryStore history;
  private final StringRedisTemplate redis;
  private final String keyPrefix;
  private final Duration ttl;
  private final int maxMessages;

  public RedisBackedChatMemoryStore(
      MongoChatMemoryStore history,
      StringRedisTemplate redis,
      @Value("${memory.redis.key-prefix:xiaozhi:memory}") String keyPrefix,
      @Value("${memory.redis.ttl:12h}") Duration ttl,
      @Value("${memory.redis.max-messages:200}") int maxMessages) {
    this.history = history;
    this.redis = redis;
    this.keyPrefix = keyPrefix;
    this.ttl = ttl;
    this.maxMessages = Math.max(2, maxMessages);
  }

  @Override
  public List<ChatMessage> getMessages(Object memoryId) {
    try {
      String cached = redis.opsForValue().get(key(memoryId));
      if (cached != null && !cached.isBlank()) {
        return ChatMessageDeserializer.messagesFromJson(cached);
      }
    } catch (RuntimeException error) {
      log.warn("Redis会话读取失败，回源MongoDB: memoryId={}, reason={}", memoryId, error.getMessage());
    }
    List<ChatMessage> messages = recent(history.getMessages(memoryId));
    cache(memoryId, messages);
    return messages;
  }

  @Override
  public void updateMessages(Object memoryId, List<ChatMessage> messages) {
    List<ChatMessage> safe = messages == null ? List.of() : List.copyOf(messages);
    history.updateMessages(memoryId, safe);
    cache(memoryId, safe);
  }

  public synchronized void appendExchange(
      Object memoryId, String userMessage, String assistantMessage) {
    List<ChatMessage> messages = new ArrayList<>(getMessages(memoryId));
    messages.add(UserMessage.from(userMessage));
    messages.add(AiMessage.from(assistantMessage));
    updateMessages(memoryId, messages);
  }

  @Override
  public void deleteMessages(Object memoryId) {
    history.deleteMessages(memoryId);
    try {
      redis.delete(key(memoryId));
    } catch (RuntimeException error) {
      log.warn("MongoDB消息已删除，但Redis缓存清理失败: memoryId={}, reason={}", memoryId, error.getMessage());
    }
  }

  private void cache(Object memoryId, List<ChatMessage> messages) {
    try {
      redis.opsForValue().set(key(memoryId), ChatMessageSerializer.messagesToJson(messages), ttl);
    } catch (RuntimeException error) {
      log.warn("MongoDB消息已持久化，但Redis同步失败: memoryId={}, reason={}", memoryId, error.getMessage());
    }
  }

  private List<ChatMessage> recent(List<ChatMessage> messages) {
    if (messages == null || messages.size() <= maxMessages) {
      return messages == null ? List.of() : List.copyOf(messages);
    }
    return List.copyOf(messages.subList(messages.size() - maxMessages, messages.size()));
  }

  public List<ChatMessage> getPersistentMessages(Object memoryId) {
    return List.copyOf(history.getMessages(memoryId));
  }

  public void refreshFromMongo(Object memoryId) {
    cache(memoryId, recent(history.getMessages(memoryId)));
  }

  public void compactToRecent(Object memoryId, int messageCount) {
    List<ChatMessage> complete = history.getMessages(memoryId);
    int keep = Math.max(2, messageCount);
    List<ChatMessage> compacted =
        complete.size() <= keep
            ? complete
            : complete.subList(complete.size() - keep, complete.size());
    cache(memoryId, List.copyOf(compacted));
  }

  private String key(Object memoryId) {
    return keyPrefix + ":messages:" + memoryId;
  }
}
