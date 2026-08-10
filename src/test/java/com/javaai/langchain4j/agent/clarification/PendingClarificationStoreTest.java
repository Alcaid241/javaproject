package com.javaai.langchain4j.agent.clarification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.perception.GoalResolutionStatus;
import com.javaai.langchain4j.agent.perception.ResolvedConversationGoal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class PendingClarificationStoreTest {

  @Test
  void savesWithTtlAndRestoresThePartialGoal() {
    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> values = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(values);

    ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    PendingClarificationStore store =
        new PendingClarificationStore(redis, json, "test-memory", Duration.ofMinutes(30));
    ResolvedConversationGoal goal =
        new ResolvedConversationGoal(
            "比较它们的净利润",
            null,
            null,
            List.of(),
            List.of(2023),
            List.of("净利润"),
            List.of(),
            List.of(),
            null,
            GoalResolutionStatus.NEEDS_CLARIFICATION,
            List.of(),
            List.of("banks"),
            0.7,
            Map.of(),
            null);

    store.save(7L, 9L, goal, "请问要比较哪些银行？");

    ArgumentCaptor<String> serialized = ArgumentCaptor.forClass(String.class);
    verify(values)
        .set(
            eq("test-memory:pending-clarification:7:9"),
            serialized.capture(),
            eq(Duration.ofMinutes(30)));
    when(values.get(anyString())).thenReturn(serialized.getValue());

    PendingClarification restored = store.find(7L, 9L).orElseThrow();
    assertThat(restored.question()).isEqualTo("请问要比较哪些银行？");
    assertThat(restored.partialGoal().metrics()).containsExactly("净利润");
    assertThat(restored.partialGoal().missingFields()).containsExactly("banks");
  }
}
