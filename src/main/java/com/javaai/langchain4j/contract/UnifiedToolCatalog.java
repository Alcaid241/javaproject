/** 文件职责：维护对应能力的注册、发现和元数据目录。 */
package com.javaai.langchain4j.contract;

import com.javaai.langchain4j.agent.tool.AgentTool;
import com.javaai.langchain4j.mcp.SimpleMcpTool;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Single discovery view for local Agent tools and MCP-exposed tools. */
@Component
public class UnifiedToolCatalog {
  private final Map<String, ToolDescriptor> descriptors;

  public UnifiedToolCatalog(List<AgentTool> agentTools, List<SimpleMcpTool> mcpTools) {
    Map<String, ToolDescriptor> discovered = new LinkedHashMap<>();
    agentTools.forEach(tool -> register(discovered, tool.descriptor()));
    mcpTools.forEach(tool -> register(discovered, tool.descriptor()));
    descriptors = Map.copyOf(discovered);
  }

  public List<ToolDescriptor> descriptors() {
    return List.copyOf(descriptors.values());
  }

  public ToolDescriptor require(String id) {
    ToolDescriptor descriptor = descriptors.get(id);
    if (descriptor == null) throw new IllegalArgumentException("工具未注册: " + id);
    return descriptor;
  }

  private void register(Map<String, ToolDescriptor> target, ToolDescriptor descriptor) {
    if (target.putIfAbsent(descriptor.id(), descriptor) != null) {
      throw new IllegalStateException("统一工具ID重复: " + descriptor.id());
    }
  }
}
