/** 文件职责：执行对应流程的规则校验、保护或决策判断。 */
package com.javaai.langchain4j.agent.resilience;

import com.javaai.langchain4j.agent.skill.SkillResult;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;

@Component
public class FailureClassifier {
  public FailureType classify(Throwable error, SkillResult result) {
    if (error instanceof TimeoutException) return FailureType.LLM_TIMEOUT;
    if (result != null && result.success() && number(result.data().get("count")) == 0) {
      return FailureType.EMPTY_RETRIEVAL;
    }
    String message =
        ((error == null ? "" : error.getClass().getName() + " " + error.getMessage())
                + " "
                + (result == null ? "" : result.error()))
            .toLowerCase(Locale.ROOT);
    if (contains(message, "timeout", "timed out", "超时")) return FailureType.LLM_TIMEOUT;
    if (contains(message, "json", "jackson", "parse", "解析")) return FailureType.JSON_PARSE;
    if (contains(message, "neo4j", "bolt", "service unavailable", "connection refused"))
      return FailureType.NEO4J_CONNECTION;
    if (contains(message, "forbidden", "unauthorized", "access denied", "权限", "403", "401"))
      return FailureType.PERMISSION_DENIED;
    if (contains(message, "missing", "required parameter", "参数缺失", "不能为空"))
      return FailureType.MISSING_PARAMETER;
    if (result != null && result.retryable()) return FailureType.TRANSIENT;
    return FailureType.PERMANENT;
  }

  private int number(Object value) {
    return value instanceof Number n ? n.intValue() : -1;
  }

  private boolean contains(String value, String... tokens) {
    for (String token : tokens) if (value.contains(token)) return true;
    return false;
  }
}
