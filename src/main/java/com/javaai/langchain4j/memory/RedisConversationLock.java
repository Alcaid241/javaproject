/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.memory;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisConversationLock {
  private static final DefaultRedisScript<Long> RELEASE =
      new DefaultRedisScript<>(
          "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else"
              + " return 0 end",
          Long.class);
  private final StringRedisTemplate redis;
  private final String prefix;

  public RedisConversationLock(
      StringRedisTemplate redis,
      @Value("${memory.redis.key-prefix:xiaozhi:memory}") String prefix) {
    this.redis = redis;
    this.prefix = prefix;
  }

  public String tryAcquire(Long userId, Long conversationId, Duration ttl) {
    String token = UUID.randomUUID().toString();
    Boolean acquired = redis.opsForValue().setIfAbsent(key(userId, conversationId), token, ttl);
    return Boolean.TRUE.equals(acquired) ? token : null;
  }

  public void release(Long userId, Long conversationId, String token) {
    if (token != null) redis.execute(RELEASE, List.of(key(userId, conversationId)), token);
  }

  private String key(Long userId, Long conversationId) {
    return prefix + ":compression-lock:" + userId + ":" + conversationId;
  }
}
