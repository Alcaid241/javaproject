/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.reflection.ReflectionReport;
import com.javaai.langchain4j.agent.reflection.ReflectionService;
import com.javaai.langchain4j.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/agent/reflection")
@Tag(name = "Agent 反思分析", description = "执行和查询 Agent 历史运行反思报告")
public class AgentReflectionController {
  private final ReflectionService reflection;

  public AgentReflectionController(ReflectionService reflection) {
    this.reflection = reflection;
  }

  /** 对指定时间窗口内的 Agent 运行数据执行一次反思分析。 */
  @Operation(summary = "执行 Agent 反思分析")
  @PostMapping("/run")
  public ApiResponse<ReflectionReport> run(
      @RequestParam(name = "windowDays", defaultValue = "7") int windowDays) {
    return ApiResponse.success("Reflection 分析完成", reflection.run(windowDays));
  }

  /** 查询最近一次生成的 Agent 反思报告。 */
  @Operation(summary = "查询最新反思报告")
  @GetMapping("/latest")
  public ApiResponse<ReflectionReport> latest() {
    return ApiResponse.success("获取 Reflection 报告成功", reflection.latest());
  }
}
