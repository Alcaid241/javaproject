/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import com.javaai.langchain4j.knowledge.ingestion.KnowledgeGraphSpaceCleanerRouter;
import java.nio.file.Files;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeDocumentDeletionService {

  private static final Logger log = LoggerFactory.getLogger(KnowledgeDocumentDeletionService.class);

  private final KnowledgeTaskStore taskStore;
  private final KnowledgeChunkTaskStore chunkTaskStore;
  private final KnowledgeGraphSpaceCleanerRouter graphCleaner;
  private final KnowledgeTaskCoordinator coordinator;
  private final Set<UUID> activeDeletions = ConcurrentHashMap.newKeySet();

  public KnowledgeDocumentDeletionService(
      KnowledgeTaskStore taskStore,
      KnowledgeChunkTaskStore chunkTaskStore,
      KnowledgeGraphSpaceCleanerRouter graphCleaner,
      KnowledgeTaskCoordinator coordinator) {
    this.taskStore = taskStore;
    this.chunkTaskStore = chunkTaskStore;
    this.graphCleaner = graphCleaner;
    this.coordinator = coordinator;
  }

  @Async("knowledgeTaskExecutor")
  public void cleanup(UUID documentId) {
    if (!activeDeletions.add(documentId)) return;
    ReentrantLock taskLock = coordinator.lockFor(documentId);
    taskLock.lock();
    try {
      KnowledgeDocumentTask task = taskStore.find(documentId).orElse(null);
      if (task == null) return;
      graphCleaner.deleteDocument(task.getGraphSpace(), documentId.toString());
      Files.deleteIfExists(task.getStoredPath());
      chunkTaskStore.deleteForDocument(documentId.toString());
      taskStore.remove(documentId);
      log.info("知识文档级联删除完成: taskId={}, fileName={}", documentId, task.getFileName());
    } catch (Throwable throwable) {
      String message = readableMessage(throwable);
      taskStore
          .find(documentId)
          .ifPresent(
              task -> {
                task.markDeleteFailed(message);
                taskStore.save(task);
              });
      log.error("知识文档级联删除失败，等待补偿重试: taskId={}, error={}", documentId, message, throwable);
    } finally {
      taskLock.unlock();
      activeDeletions.remove(documentId);
      coordinator.clear(documentId);
    }
  }

  private String readableMessage(Throwable throwable) {
    Throwable current = throwable;
    while (current.getCause() != null) current = current.getCause();
    String message = current.getMessage();
    if (message == null || message.isBlank()) message = throwable.getClass().getSimpleName();
    return message.length() > 500 ? message.substring(0, 500) : message;
  }
}
