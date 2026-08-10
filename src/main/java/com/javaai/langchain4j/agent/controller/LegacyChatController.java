package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.task.AgentEventType;
import com.javaai.langchain4j.agent.task.AgentTaskCreated;
import com.javaai.langchain4j.agent.task.AgentTaskEventBus;
import com.javaai.langchain4j.agent.task.AgentTaskRequest;
import com.javaai.langchain4j.agent.task.AgentTaskService;
import com.javaai.langchain4j.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/** 兼容旧文本流协议；所有业务路由、感知、澄清、规划和执行均委托给统一任务管线。 */
@Tag(name = "硅谷小智")
@RestController
@RequestMapping("/Xiaozhi")
public class LegacyChatController {
  private static final String DONE = "\n__XIAOZHI_DONE__";
  private final AgentTaskService tasks;
  private final AgentTaskEventBus events;

  public LegacyChatController(AgentTaskService tasks, AgentTaskEventBus events) {
    this.tasks = tasks;
    this.events = events;
  }

  /** 使用旧版纯文本流协议发起对话，内部仍委托给统一 Agent 任务管线。 */
  @Operation(summary = "对话（兼容文本流）")
  @PostMapping(value = "/chat", produces = "text/stream;charset=utf-8")
  public Flux<String> chat(@RequestBody AgentTaskRequest form, @AuthenticationPrincipal User user) {
    AgentTaskCreated created =
        tasks.create(user.getId(), form);
    return events
        .events(created.taskId())
        .takeUntil(
            event ->
                event.type() == AgentEventType.TASK_COMPLETED
                    || event.type() == AgentEventType.TASK_CANCELLED
                    || event.type() == AgentEventType.STEP_FAILED)
        .concatMap(
            event -> {
              if (event.type() == AgentEventType.ANSWER_CHUNK) {
                Object chunk = event.data().get("chunk");
                return chunk == null ? Flux.empty() : Flux.just(String.valueOf(chunk));
              }
              if (event.type() == AgentEventType.STEP_FAILED) {
                return Flux.just(event.message());
              }
              return Flux.empty();
            })
        .concatWithValues(DONE);
  }
}
