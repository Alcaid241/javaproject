/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.memory;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisWorkingContextStore implements WorkingContextStore {
  private final StringRedisTemplate redis;
  private final ObjectMapper objectMapper;
  private final String keyPrefix;
  private final Duration ttl;

  public RedisWorkingContextStore(
      StringRedisTemplate redis,
      ObjectMapper objectMapper,
      @Value("${memory.redis.key-prefix:xiaozhi:memory}") String keyPrefix,
      @Value("${memory.redis.ttl:12h}") Duration ttl) {
    this.redis = redis;
    this.objectMapper = objectMapper;
    this.keyPrefix = keyPrefix;
    this.ttl = ttl;
  }

  @Override
  public Optional<WorkingContext> find(Long conversationId, Long userId) {
    try {
      String json = redis.opsForValue().get(key(conversationId, userId));
      if (json == null || json.isBlank()) return Optional.empty();
      return Optional.of(objectMapper.readValue(json, WorkingContext.class));
    } catch (Exception error) {
      throw new IllegalStateException("Redis工作上下文读取失败", error);
    }
  }

  @Override
  public void save(WorkingContext context) {
    try {
      redis
          .opsForValue()
          .set(
              key(context.conversationId(), context.userId()),
              objectMapper.writeValueAsString(context),
              ttl);
    } catch (Exception error) {
      throw new IllegalStateException("Redis工作上下文保存失败", error);
    }
  }

  @Override
  public void delete(Long conversationId, Long userId) {
    redis.delete(key(conversationId, userId));
  }

  private String key(Long conversationId, Long userId) {
    return keyPrefix + ":context:" + userId + ":" + conversationId;
  }
}
