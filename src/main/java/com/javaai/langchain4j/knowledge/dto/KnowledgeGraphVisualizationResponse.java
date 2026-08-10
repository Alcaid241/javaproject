/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.knowledge.dto;

import java.util.List;
import java.util.Map;

public record KnowledgeGraphVisualizationResponse(
    List<Node> nodes, List<Edge> edges, int documentCount, int entityCount, int relationCount) {
  public record Node(
      String id,
      String label,
      String type,
      String description,
      String documentName,
      Map<String, Object> properties) {
    public Node {
      properties = properties == null ? Map.of() : Map.copyOf(properties);
    }

    public Node(String id, String label, String type, String description, String documentName) {
      this(id, label, type, description, documentName, Map.of());
    }
  }

  public record Edge(
      String id, String source, String target, String type, String evidence, String documentName) {}
}
