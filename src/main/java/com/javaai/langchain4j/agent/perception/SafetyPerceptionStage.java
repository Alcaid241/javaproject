/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.perception;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class SafetyPerceptionStage {
  private final PerceptionSafetyGuard guard;

  public SafetyPerceptionStage(PerceptionSafetyGuard guard) {
    this.guard = guard;
  }

  public Optional<PerceptionResult> analyze(String message) {
    PerceptionSafetyGuard.SafetyDecision decision = guard.inspect(message);
    if (!decision.blocked()) return Optional.empty();
    return Optional.of(
        new PerceptionResult(
            false,
            false,
            DomainType.OUT_OF_SCOPE,
            IntentType.OTHER,
            List.of(),
            List.of(),
            List.of(),
            OutputFormat.DEFAULT,
            RiskLevel.HIGH,
            List.of(),
            1,
            decision.reason(),
            "该问题不符合系统使用规范，无法为您解答。"));
  }
}
