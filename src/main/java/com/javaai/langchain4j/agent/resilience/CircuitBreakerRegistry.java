/** 文件职责：维护对应能力的注册、发现和元数据目录。 */
package com.javaai.langchain4j.agent.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
public class CircuitBreakerRegistry {
  private final io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry delegate;

  public CircuitBreakerRegistry() {
    CircuitBreakerConfig config =
        CircuitBreakerConfig.custom()
            .failureRateThreshold(50)
            .minimumNumberOfCalls(4)
            .slidingWindowSize(6)
            .waitDurationInOpenState(Duration.ofSeconds(20))
            .permittedNumberOfCallsInHalfOpenState(2)
            .build();
    this.delegate = io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry.of(config);
  }

  public CircuitBreaker forSkill(String skillId) {
    String service = skillId.contains("graph") ? "neo4j" : skillId;
    return delegate.circuitBreaker(service);
  }
}
