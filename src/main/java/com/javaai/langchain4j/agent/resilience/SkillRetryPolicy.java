/** 文件职责：执行对应流程的规则校验、保护或决策判断。 */
package com.javaai.langchain4j.agent.resilience;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SkillRetryPolicy {
  private final Duration defaultTimeout;

  public SkillRetryPolicy(@Value("${agent.skill.timeout-seconds:45}") long timeoutSeconds) {
    this.defaultTimeout = Duration.ofSeconds(Math.max(5, timeoutSeconds));
  }

  public Duration timeout(String skillId) {
    return defaultTimeout;
  }

  public int maxRetries(String skillId, FailureType type) {
    return switch (type) {
      case LLM_TIMEOUT -> 2;
      case JSON_PARSE, EMPTY_RETRIEVAL -> 1;
      case NEO4J_CONNECTION -> 1;
      case TRANSIENT -> skillId.startsWith("knowledge.") ? 1 : 2;
      case MISSING_PARAMETER, PERMISSION_DENIED, PERMANENT -> 0;
    };
  }

  public long backoffMillis(FailureType type, int retryNumber) {
    return type == FailureType.NEO4J_CONNECTION ? 300L * retryNumber : 100L * retryNumber;
  }
}
