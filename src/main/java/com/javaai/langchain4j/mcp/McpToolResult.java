/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.mcp;

public record McpToolResult(String toolName, boolean success, String content, String error) {

  public static McpToolResult ok(String toolName, String content) {
    return new McpToolResult(toolName, true, content, null);
  }

  public static McpToolResult fail(String toolName, String error) {
    return new McpToolResult(toolName, false, null, error);
  }
}
