/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.contract;

import java.util.Map;

/** Transport-neutral capability description shared by local skills and MCP tools. */
public record ToolDescriptor(
    String id,
    String version,
    String category,
    String description,
    Map<String, Object> inputSchema,
    Map<String, Object> outputSchema,
    boolean remote)
    implements VersionedContract {
  public ToolDescriptor {
    if (id == null || id.isBlank()) throw new IllegalArgumentException("工具ID不能为空");
    version = version == null || version.isBlank() ? "1.0.0" : version;
    category = category == null ? "general" : category;
    description = description == null ? "" : description;
    inputSchema = inputSchema == null ? Map.of() : Map.copyOf(inputSchema);
    outputSchema = outputSchema == null ? Map.of() : Map.copyOf(outputSchema);
  }
}
