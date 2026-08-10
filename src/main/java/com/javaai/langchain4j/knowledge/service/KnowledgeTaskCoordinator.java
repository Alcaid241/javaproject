/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Component;

@Component
public class KnowledgeTaskCoordinator {

  private final ConcurrentMap<UUID, ReentrantLock> locks = new ConcurrentHashMap<>();
  private final ConcurrentMap<UUID, AtomicBoolean> cancellationFlags = new ConcurrentHashMap<>();

  public ReentrantLock lockFor(UUID documentId) {
    return locks.computeIfAbsent(documentId, ignored -> new ReentrantLock());
  }

  public void requestCancellation(UUID documentId) {
    cancellationFlags.computeIfAbsent(documentId, ignored -> new AtomicBoolean()).set(true);
  }

  public boolean isCancellationRequested(UUID documentId) {
    return cancellationFlags.getOrDefault(documentId, new AtomicBoolean(false)).get();
  }

  public void clear(UUID documentId) {
    cancellationFlags.remove(documentId);
    ReentrantLock lock = locks.get(documentId);
    if (lock != null && !lock.isLocked() && !lock.hasQueuedThreads()) {
      locks.remove(documentId, lock);
    }
  }
}
