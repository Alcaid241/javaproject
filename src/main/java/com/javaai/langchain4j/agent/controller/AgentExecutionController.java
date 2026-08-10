/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.orchestrator.AgentExecutionDetails;
import com.javaai.langchain4j.agent.orchestrator.AgentExecutionQueryService;
import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.user.entity.User;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/agent/executions")
public class AgentExecutionController {
  private final AgentExecutionQueryService queryService;

  public AgentExecutionController(AgentExecutionQueryService queryService) {
    this.queryService = queryService;
  }

  @GetMapping("/{executionId}")
  public ApiResponse<AgentExecutionDetails> get(
      @PathVariable("executionId") String executionId, @AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", queryService.requireOwned(executionId, user.getId()));
  }
}
