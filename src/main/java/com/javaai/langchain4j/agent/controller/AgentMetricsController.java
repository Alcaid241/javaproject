/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.observability.AgentAuditService;
import com.javaai.langchain4j.common.ApiResponse;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/agent/metrics")
public class AgentMetricsController {
  private final AgentAuditService audit;

  public AgentMetricsController(AgentAuditService audit) {
    this.audit = audit;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> metrics() {
    return ApiResponse.success("获取成功", audit.metrics());
  }
}
