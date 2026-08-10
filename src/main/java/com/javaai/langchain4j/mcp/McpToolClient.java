/** 文件职责：封装外部能力调用、资源管理或请求分发。 */
package com.javaai.langchain4j.mcp;

public interface McpToolClient {

  McpToolResult call(String toolName, McpToolRequest request);
}
