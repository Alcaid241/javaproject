/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.observability.AgentAuditService;
import com.javaai.langchain4j.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/agent/metrics")
@Tag(name = "Agent 运行指标", description = "查询 Agent 运行与审计统计指标")
public class AgentMetricsController {
  private final AgentAuditService audit;

  public AgentMetricsController(AgentAuditService audit) {
    this.audit = audit;
  }

  /** 查询 Agent 任务、步骤、检索和回答质量等运行统计。 */
  @Operation(summary = "查询 Agent 运行指标")
  @GetMapping
  public ApiResponse<Map<String, Object>> metrics() {
    return ApiResponse.success("获取成功", audit.metrics());
  }
}
