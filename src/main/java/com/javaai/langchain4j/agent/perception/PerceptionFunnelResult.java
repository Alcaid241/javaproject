/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.perception;

import com.javaai.langchain4j.contract.VersionedContract;
import java.util.List;

public record PerceptionFunnelResult(
    PerceptionResult result,
    RequestRoute route,
    List<PerceptionStageTrace> stages,
    ResolvedConversationGoal goal)
    implements VersionedContract {
  public PerceptionFunnelResult {
    stages = stages == null ? List.of() : List.copyOf(stages);
  }

  public PerceptionFunnelResult(
      PerceptionResult result, RequestRoute route, List<PerceptionStageTrace> stages) {
    this(result, route, stages, null);
  }
}
