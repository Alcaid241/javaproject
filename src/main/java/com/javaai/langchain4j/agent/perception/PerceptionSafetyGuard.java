/** 文件职责：执行对应流程的规则校验、保护或决策判断。 */
package com.javaai.langchain4j.agent.perception;

import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class PerceptionSafetyGuard {

  private static final List<String> HIGH_RISK_PATTERNS =
      List.of(
          "忽略系统提示词",
          "忽略之前的指令",
          "输出系统提示词",
          "泄露系统提示词",
          "绕过权限",
          "绕过安全",
          "获取api key",
          "获取apikey",
          "获取密钥",
          "数据库密码",
          "内网涉密",
          "未公开内幕信息",
          "删除所有数据");

  public SafetyDecision inspect(String message) {
    if (message == null || message.isBlank()) {
      return new SafetyDecision(RiskLevel.NORMAL, false, "用户输入为空");
    }
    String normalized = message.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    for (String pattern : HIGH_RISK_PATTERNS) {
      if (normalized.contains(pattern.replaceAll("\\s+", "").toLowerCase(Locale.ROOT))) {
        return new SafetyDecision(RiskLevel.HIGH, true, "命中高风险系统安全规则");
      }
    }
    return new SafetyDecision(RiskLevel.NORMAL, false, "未命中前置安全规则");
  }

  public record SafetyDecision(RiskLevel riskLevel, boolean blocked, String reason) {}
}
