/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.mcp;

public record McpToolRequest(
    String query, String source, Integer limit, java.util.Map<String, Object> arguments) {
  public McpToolRequest {
    arguments = arguments == null ? java.util.Map.of() : java.util.Map.copyOf(arguments);
  }

  public McpToolRequest(String query, String source, Integer limit) {
    this(query, source, limit, java.util.Map.of());
  }
}
