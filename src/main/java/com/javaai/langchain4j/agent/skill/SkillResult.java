/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.skill;

import com.javaai.langchain4j.contract.VersionedContract;
import java.util.List;
import java.util.Map;

public record SkillResult(
    boolean success,
    boolean retryable,
    String summary,
    Map<String, Object> data,
    List<String> evidence,
    String error)
    implements VersionedContract {
  public SkillResult {
    data = data == null ? Map.of() : Map.copyOf(data);
    evidence = evidence == null ? List.of() : List.copyOf(evidence);
  }

  public static SkillResult success(
      String summary, Map<String, Object> data, List<String> evidence) {
    return new SkillResult(true, false, summary, data, evidence, null);
  }

  public static SkillResult failure(String error, boolean retryable) {
    return new SkillResult(false, retryable, "", Map.of(), List.of(), error);
  }
}
