/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.agent.task;

import com.javaai.langchain4j.agent.observability.AgentEventStore;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

@Component
public class AgentTaskEventBus {
  private final ConcurrentHashMap<String, Sinks.Many<AgentTaskEvent>> streams =
      new ConcurrentHashMap<>();
  private final AgentEventStore store;

  public AgentTaskEventBus() {
    this.store = null;
  }

  @Autowired
  public AgentTaskEventBus(AgentEventStore store) {
    this.store = store;
  }

  public void publish(AgentTaskEvent event) {
    if (store != null) store.append(event);
    sink(event.taskId()).tryEmitNext(event);
  }

  public Flux<AgentTaskEvent> events(String taskId) {
    if (store == null) return sink(taskId).asFlux();
    java.util.List<AgentTaskEvent> history = store.find(taskId);
    return Flux.concat(Flux.fromIterable(history), sink(taskId).asFlux().skip(history.size()));
  }

  public void complete(String taskId) {
    Sinks.Many<AgentTaskEvent> sink = streams.get(taskId);
    if (sink != null) sink.tryEmitComplete();
  }

  private Sinks.Many<AgentTaskEvent> sink(String id) {
    return streams.computeIfAbsent(id, ignored -> Sinks.many().replay().limit(100));
  }
}
