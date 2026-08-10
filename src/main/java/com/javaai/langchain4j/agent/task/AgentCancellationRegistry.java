/** 文件职责：维护对应能力的注册、发现和元数据目录。 */
package com.javaai.langchain4j.agent.task;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class AgentCancellationRegistry {
  private final Set<String> cancelled = ConcurrentHashMap.newKeySet();

  public void cancel(String id) {
    cancelled.add(id);
  }

  public boolean isCancelled(String id) {
    return cancelled.contains(id);
  }

  public void clear(String id) {
    cancelled.remove(id);
  }
}
