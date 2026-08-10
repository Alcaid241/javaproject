/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.validation;

import com.javaai.langchain4j.agent.orchestrator.AgentExecutionResult;
import java.util.*;
import java.util.regex.*;
import org.springframework.stereotype.Service;

@Service
public class AnswerValidationService {
  private static final Pattern SENTENCE = Pattern.compile("[^。！？\\n]+[。！？]?|\\n");
  private static final Pattern NUMERIC_CLAIM =
      Pattern.compile(
          "(?<![\\d.])([+-]?\\d{1,3}(?:,\\d{3})*(?:\\.\\d+)?|[+-]?\\d+(?:\\.\\d+)?)\\s*(%|％|亿元|万元|元|百分点)");

  public ValidationResult validate(String answer, AgentExecutionResult execution) {
    if (answer == null || answer.isBlank()) return new ValidationResult("", 0, List.of());
    String evidence =
        execution.observations().values().stream()
            .flatMap(result -> result.evidence().stream())
            .reduce("", (a, b) -> a + "\n" + b)
            .replace(",", "");
    Matcher sentences = SENTENCE.matcher(answer);
    StringBuilder validated = new StringBuilder();
    List<String> rejected = new ArrayList<>();
    while (sentences.find()) {
      String sentence = sentences.group();
      Matcher claims = NUMERIC_CLAIM.matcher(sentence);
      boolean hasClaim = false;
      boolean supported = true;
      while (claims.find()) {
        hasClaim = true;
        String token = (claims.group(1) + claims.group(2)).replace(",", "");
        if (!evidence.contains(token)) {
          supported = false;
          break;
        }
      }
      if (hasClaim && !supported) {
        rejected.add(sentence.trim());
        validated.append("（该数值结论缺少可核验的原文证据，已省略）");
      } else validated.append(sentence);
    }
    return new ValidationResult(validated.toString(), rejected.size(), List.copyOf(rejected));
  }

  public record ValidationResult(
      String answer, int rejectedClaims, List<String> rejectedSentences) {}
}
