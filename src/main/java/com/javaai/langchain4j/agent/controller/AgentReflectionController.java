/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.reflection.ReflectionReport;
import com.javaai.langchain4j.agent.reflection.ReflectionService;
import com.javaai.langchain4j.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/agent/reflection")
public class AgentReflectionController {
  private final ReflectionService reflection;

  public AgentReflectionController(ReflectionService reflection) {
    this.reflection = reflection;
  }

  @PostMapping("/run")
  public ApiResponse<ReflectionReport> run(
      @RequestParam(name = "windowDays", defaultValue = "7") int windowDays) {
    return ApiResponse.success("Reflection 分析完成", reflection.run(windowDays));
  }

  @GetMapping("/latest")
  public ApiResponse<ReflectionReport> latest() {
    return ApiResponse.success("获取 Reflection 报告成功", reflection.latest());
  }
}
