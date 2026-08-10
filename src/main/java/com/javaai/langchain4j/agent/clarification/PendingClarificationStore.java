package com.javaai.langchain4j.agent.clarification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.perception.ResolvedConversationGoal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class PendingClarificationStore {
  private final StringRedisTemplate redis;
  private final ObjectMapper json;
  private final String keyPrefix;
  private final Duration ttl;

  public PendingClarificationStore(
      StringRedisTemplate redis,
      ObjectMapper json,
      @Value("${memory.redis.key-prefix:xiaozhi:memory}") String keyPrefix,
      @Value("${agent.clarification.ttl:30m}") Duration ttl) {
    this.redis = redis;
    this.json = json;
    this.keyPrefix = keyPrefix;
    this.ttl = ttl;
  }

  public void save(
      Long userId, Long conversationId, ResolvedConversationGoal partialGoal, String question) {
    try {
      PendingClarification value =
          new PendingClarification(
              userId, conversationId, partialGoal, question, LocalDateTime.now());
      redis.opsForValue().set(key(userId, conversationId), json.writeValueAsString(value), ttl);
    } catch (Exception error) {
      throw new IllegalStateException("待澄清目标保存失败", error);
    }
  }

  public Optional<PendingClarification> find(Long userId, Long conversationId) {
    try {
      String value = redis.opsForValue().get(key(userId, conversationId));
      if (value == null || value.isBlank()) return Optional.empty();
      return Optional.of(json.readValue(value, PendingClarification.class));
    } catch (Exception error) {
      throw new IllegalStateException("待澄清目标读取失败", error);
    }
  }

  public String context(PendingClarification pending) {
    try {
      return "【待澄清状态】\n" + json.writeValueAsString(pending);
    } catch (Exception error) {
      throw new IllegalStateException("待澄清目标序列化失败", error);
    }
  }

  public void clear(Long userId, Long conversationId) {
    redis.delete(key(userId, conversationId));
  }

  private String key(Long userId, Long conversationId) {
    return keyPrefix + ":pending-clarification:" + userId + ":" + conversationId;
  }
}
