/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.observability.AgentTrace;
import com.javaai.langchain4j.agent.observability.AgentTraceService;
import com.javaai.langchain4j.agent.orchestrator.AgentExecutionDetails;
import com.javaai.langchain4j.agent.task.*;
import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/agent/tasks")
@Tag(name = "Agent 任务", description = "创建、查询、订阅、追踪和取消 Agent 问答任务")
public class AgentTaskController {
  private final AgentTaskService tasks;
  private final AgentTaskEventBus events;
  private final AgentTraceService traces;

  public AgentTaskController(
      AgentTaskService tasks, AgentTaskEventBus events, AgentTraceService traces) {
    this.tasks = tasks;
    this.events = events;
    this.traces = traces;
  }

  /** 根据用户问题创建异步 Agent 任务，并返回可供后续查询的任务 ID。 */
  @Operation(summary = "创建 Agent 任务")
  @PostMapping
  public ApiResponse<AgentTaskCreated> create(
      @RequestBody AgentTaskRequest request, @AuthenticationPrincipal User user) {
    return ApiResponse.success("任务已创建", tasks.create(user.getId(), request));
  }

  /** 查询当前用户拥有的 Agent 任务状态、执行步骤和最终结果。 */
  @Operation(summary = "查询 Agent 任务详情")
  @GetMapping("/{taskId}")
  public ApiResponse<AgentExecutionDetails> get(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", tasks.get(taskId, user.getId()));
  }

  /** 通过 SSE 持续推送任务步骤、回答文本块和完成状态。 */
  @Operation(summary = "订阅 Agent 任务事件流")
  @GetMapping(value = "/{taskId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public Flux<ServerSentEvent<AgentTaskEvent>> eventStream(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    tasks.get(taskId, user.getId());
    return events
        .events(taskId)
        .map(event -> ServerSentEvent.builder(event).event(event.type().name()).build());
  }

  /** 查询 Agent 任务的感知、规划、Skill 执行等完整追踪信息。 */
  @Operation(summary = "查询 Agent 任务执行轨迹")
  @GetMapping("/{taskId}/trace")
  public ApiResponse<AgentTrace> trace(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    tasks.get(taskId, user.getId());
    return ApiResponse.success("Execution trace", traces.trace(taskId));
  }

  /** 请求取消当前用户拥有且仍在执行中的 Agent 任务。 */
  @Operation(summary = "取消 Agent 任务")
  @PostMapping("/{taskId}/cancel")
  public ApiResponse<Void> cancel(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    tasks.cancel(taskId, user.getId());
    return ApiResponse.success("任务已取消", null);
  }
}
