/** 文件职责：封装外部能力调用、资源管理或请求分发。 */
package com.javaai.langchain4j.mcp;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class McpSseToolClient implements McpToolClient {

  private final WebClient webClient;
  private final Duration timeout;

  public McpSseToolClient(
      @Value("${mcp.server.base-url:http://localhost:8088}") String baseUrl,
      @Value("${mcp.server.token:}") String token,
      @Value("${mcp.server.timeout-seconds:120}") long timeoutSeconds) {
    WebClient.Builder builder = WebClient.builder().baseUrl(baseUrl);
    if (token != null && !token.isBlank())
      builder.defaultHeader("Authorization", "Bearer " + token.trim());
    this.webClient = builder.build();
    this.timeout = Duration.ofSeconds(Math.max(5, Math.min(timeoutSeconds, 600)));
  }

  @Override
  public McpToolResult call(String toolName, McpToolRequest request) {
    try {
      String response =
          webClient
              .post()
              .uri("/mcp/tools/{toolName}", toolName)
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .bodyValue(request)
              .retrieve()
              .bodyToMono(String.class)
              .timeout(timeout)
              .onErrorResume(e -> Mono.empty())
              .block();

      if (response == null) {
        return McpToolResult.fail(toolName, "Empty response from MCP server");
      }
      return McpToolResult.ok(toolName, response);
    } catch (Exception e) {
      return McpToolResult.fail(toolName, "MCP SSE client error: " + e.getMessage());
    }
  }
}
