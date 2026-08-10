/** 文件职责：执行对应流程的规则校验、保护或决策判断。 */
package com.javaai.langchain4j.agent.orchestrator;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class ReactExecutionPolicy {
  private final int maxRounds;
  private final int maxToolCalls;
  private final Duration maxDuration;
  private final int maxEstimatedTokens;

  @Autowired
  public ReactExecutionPolicy(
      @Value("${agent.react.max-rounds:4}") int maxRounds,
      @Value("${agent.react.max-tool-calls:16}") int maxToolCalls,
      @Value("${agent.react.max-duration-seconds:120}") long maxDurationSeconds,
      @Value("${agent.react.max-estimated-tokens:12000}") int maxEstimatedTokens) {
    this.maxRounds = Math.max(1, maxRounds);
    this.maxToolCalls = Math.max(1, maxToolCalls);
    this.maxDuration = Duration.ofSeconds(Math.max(1, maxDurationSeconds));
    this.maxEstimatedTokens = Math.max(256, maxEstimatedTokens);
  }

  public int maxRounds() {
    return maxRounds;
  }

  public int maxToolCalls() {
    return maxToolCalls;
  }

  public Duration maxDuration() {
    return maxDuration;
  }

  public int maxEstimatedTokens() {
    return maxEstimatedTokens;
  }

  public static ReactExecutionPolicy defaults() {
    return new ReactExecutionPolicy(4, 16, 120, 12000);
  }
}
