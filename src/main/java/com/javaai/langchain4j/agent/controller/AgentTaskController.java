/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.observability.AgentTrace;
import com.javaai.langchain4j.agent.observability.AgentTraceService;
import com.javaai.langchain4j.agent.orchestrator.AgentExecutionDetails;
import com.javaai.langchain4j.agent.task.*;
import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.user.entity.User;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/agent/tasks")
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

  @PostMapping
  public ApiResponse<AgentTaskCreated> create(
      @RequestBody AgentTaskRequest request, @AuthenticationPrincipal User user) {
    return ApiResponse.success("任务已创建", tasks.create(user.getId(), request));
  }

  @GetMapping("/{taskId}")
  public ApiResponse<AgentExecutionDetails> get(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", tasks.get(taskId, user.getId()));
  }

  @GetMapping(value = "/{taskId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public Flux<ServerSentEvent<AgentTaskEvent>> eventStream(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    tasks.get(taskId, user.getId());
    return events
        .events(taskId)
        .map(event -> ServerSentEvent.builder(event).event(event.type().name()).build());
  }

  @GetMapping("/{taskId}/trace")
  public ApiResponse<AgentTrace> trace(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    tasks.get(taskId, user.getId());
    return ApiResponse.success("Execution trace", traces.trace(taskId));
  }

  @PostMapping("/{taskId}/cancel")
  public ApiResponse<Void> cancel(
      @PathVariable("taskId") String taskId, @AuthenticationPrincipal User user) {
    tasks.cancel(taskId, user.getId());
    return ApiResponse.success("任务已取消", null);
  }
}
