/** 文件职责：按用户和会话暂存等待确认的指标候选。 */
package com.javaai.langchain4j.knowledge.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.knowledge.model.PendingMetricCandidate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class PendingMetricCandidateStore {
  private final StringRedisTemplate redis;
  private final ObjectMapper json;
  private final String keyPrefix;
  private final Duration ttl;

  public PendingMetricCandidateStore(
      StringRedisTemplate redis,
      ObjectMapper json,
      @Value("${memory.redis.key-prefix:xiaozhi:memory}") String keyPrefix,
      @Value("${knowledge.metric-confirmation.ttl:12h}") Duration ttl) {
    this.redis = redis;
    this.json = json;
    this.keyPrefix = keyPrefix;
    this.ttl = ttl;
  }

  public void save(Long userId, Long conversationId, List<PendingMetricCandidate> candidates) {
    if (candidates == null || candidates.isEmpty()) return;
    try {
      redis
          .opsForValue()
          .set(key(userId, conversationId), json.writeValueAsString(candidates), ttl);
    } catch (Exception error) {
      throw new IllegalStateException("待确认指标候选保存失败", error);
    }
  }

  public List<PendingMetricCandidate> find(Long userId, Long conversationId) {
    try {
      String value = redis.opsForValue().get(key(userId, conversationId));
      if (value == null || value.isBlank()) return List.of();
      return List.copyOf(json.readValue(value, new TypeReference<List<PendingMetricCandidate>>() {}));
    } catch (Exception error) {
      throw new IllegalStateException("待确认指标候选读取失败", error);
    }
  }

  public void remove(Long userId, Long conversationId, List<Integer> zeroBasedIndexes) {
    List<PendingMetricCandidate> current = find(userId, conversationId);
    if (current.isEmpty()) return;
    List<PendingMetricCandidate> remaining = new ArrayList<>();
    for (int index = 0; index < current.size(); index++) {
      if (!zeroBasedIndexes.contains(index)) remaining.add(current.get(index));
    }
    if (remaining.isEmpty()) redis.delete(key(userId, conversationId));
    else save(userId, conversationId, remaining);
  }

  public void clear(Long userId, Long conversationId) {
    redis.delete(key(userId, conversationId));
  }

  private String key(Long userId, Long conversationId) {
    return keyPrefix + ":pending-metrics:" + userId + ":" + conversationId;
  }
}
