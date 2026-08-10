/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.agent.skill;

import com.javaai.langchain4j.contract.VersionedContract;
import java.util.List;
import java.util.Map;

/** Declarative, versioned definition of a repeatable enterprise workflow. */
public record SkillManifest(
    String id,
    String version,
    String description,
    List<String> triggers,
    List<String> workflow,
    List<String> requiredTools,
    Map<String, Object> inputSchema,
    Map<String, Object> outputSchema)
    implements VersionedContract {
  public SkillManifest {
    triggers = triggers == null ? List.of() : List.copyOf(triggers);
    workflow = workflow == null ? List.of() : List.copyOf(workflow);
    requiredTools = requiredTools == null ? List.of() : List.copyOf(requiredTools);
    inputSchema = inputSchema == null ? Map.of() : Map.copyOf(inputSchema);
    outputSchema = outputSchema == null ? Map.of() : Map.copyOf(outputSchema);
  }
}
