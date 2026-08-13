/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentStatus;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.ingestion.KnowledgeIngestionRouter;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeTaskRecoveryService {

  private static final Logger log = LoggerFactory.getLogger(KnowledgeTaskRecoveryService.class);
  private static final Set<KnowledgeDocumentStatus> RECOVERABLE =
      Set.of(
          KnowledgeDocumentStatus.QUEUED,
          KnowledgeDocumentStatus.PARSING,
          KnowledgeDocumentStatus.EXTRACTING,
          KnowledgeDocumentStatus.WRITING_GRAPH);

  private final KnowledgeTaskStore taskStore;
  private final KnowledgeIngestionRouter ingestionRouter;
  private final KnowledgeDocumentDeletionService deletionService;

  public KnowledgeTaskRecoveryService(
      KnowledgeTaskStore taskStore,
      KnowledgeIngestionRouter ingestionRouter,
      KnowledgeDocumentDeletionService deletionService) {
    this.taskStore = taskStore;
    this.ingestionRouter = ingestionRouter;
    this.deletionService = deletionService;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void recoverAfterStartup() {
    List<KnowledgeDocumentTask> tasks = taskStore.listByStatuses(RECOVERABLE);
    tasks.forEach(ingestionRouter::process);
    taskStore
        .listByStatuses(Set.of(KnowledgeDocumentStatus.CANCELLING))
        .forEach(
            task -> {
              task.cancel();
              taskStore.save(task);
            });
    retryPendingDeletions();
    if (!tasks.isEmpty()) {
      log.info("已恢复 {} 个知识文档解析任务", tasks.size());
    }
  }

  @Scheduled(fixedDelayString = "${knowledge.graph.deletion-retry-ms:60000}")
  public void retryPendingDeletions() {
    taskStore
        .listByStatuses(Set.of(KnowledgeDocumentStatus.DELETING))
        .forEach(task -> deletionService.cleanup(task.getId()));
  }
}
