/** 文件职责：定义或实现可被 Agent/MCP 调用的工具能力。 */
package com.javaai.langchain4j.mcp;

import com.javaai.langchain4j.contract.ToolDescriptor;
import java.util.Map;

public interface SimpleMcpTool {

  String name();

  String description();

  default ToolDescriptor descriptor() {
    return new ToolDescriptor(
        name(),
        "1.0.0",
        "mcp",
        description(),
        Map.of("type", "object", "required", java.util.List.of("query")),
        Map.of("type", "object"),
        true);
  }

  McpToolResult call(McpToolRequest request);
}
