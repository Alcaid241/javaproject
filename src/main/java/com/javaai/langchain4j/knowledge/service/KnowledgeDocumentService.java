/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentStatus;
import com.javaai.langchain4j.knowledge.ingestion.KnowledgeIngestionRouter;
import com.javaai.langchain4j.knowledge.ingestion.KnowledgeGraphSpaceCleanerRouter;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 知识文档生命周期的应用服务。
 *
 * <p>负责上传校验、文件落盘、文档元数据持久化和后台入库任务创建。文本抽取、切块、图谱及 向量写入由后续知识任务组件完成。
 */
@Service
public class KnowledgeDocumentService {
  private static final Logger log = LoggerFactory.getLogger(KnowledgeDocumentService.class);

  private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf");

  private final KnowledgeTaskStore taskStore;
  private final KnowledgeIngestionRouter ingestionRouter;
  private final KnowledgeGraphRepository graphRepository;
  private final KnowledgeGraphSpaceCleanerRouter graphCleaner;
  private final KnowledgeTaskCoordinator coordinator;
  private final KnowledgeDocumentDeletionService deletionService;
  private final KnowledgeChunkTaskStore chunkTaskStore;
  private final Path uploadRoot;
  private final long maxFileSize;

  public KnowledgeDocumentService(
      KnowledgeTaskStore taskStore,
      KnowledgeIngestionRouter ingestionRouter,
      KnowledgeGraphRepository graphRepository,
      KnowledgeGraphSpaceCleanerRouter graphCleaner,
      KnowledgeTaskCoordinator coordinator,
      KnowledgeDocumentDeletionService deletionService,
      KnowledgeChunkTaskStore chunkTaskStore,
      @Value("${knowledge.graph.upload-dir}") String uploadDir,
      @Value("${knowledge.graph.max-file-size-bytes}") long maxFileSize) {
    this.taskStore = taskStore;
    this.ingestionRouter = ingestionRouter;
    this.graphRepository = graphRepository;
    this.graphCleaner = graphCleaner;
    this.coordinator = coordinator;
    this.deletionService = deletionService;
    this.chunkTaskStore = chunkTaskStore;
    this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
    this.maxFileSize = maxFileSize;
  }

  public KnowledgeDocumentTask upload(MultipartFile file, Long userId) {
    validate(file);
    UUID taskId = UUID.randomUUID();
    String originalName = safeOriginalName(file.getOriginalFilename());
    String extension = extension(originalName);
    Path userDirectory = uploadRoot.resolve(String.valueOf(userId)).normalize();
    Path target = userDirectory.resolve(taskId + "." + extension).normalize();
    ensureInsideUploadRoot(target);

    try {
      Files.createDirectories(userDirectory);
      try (InputStream inputStream = file.getInputStream()) {
        Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException exception) {
      throw new IllegalStateException("保存上传文档失败", exception);
    }

    KnowledgeDocumentTask task =
        new KnowledgeDocumentTask(
            taskId, userId, originalName, file.getContentType(), file.getSize(), target,
            ingestionRouter.activePipelineId(), ingestionRouter.activePipelineId());
    taskStore.save(task);
    ingestionRouter.process(task);
    return task;
  }

  public List<KnowledgeDocumentTask> list(Long userId) {
    try {
      restoreCompletedTasks(userId);
    } catch (Exception error) {
      log.warn("Neo4j不可用，共享文档列表降级为MySQL主数据: reason={}", error.getMessage());
    }
    return taskStore.listAll();
  }

  public KnowledgeDocumentTask reparse(UUID id, Long userId) {
    KnowledgeDocumentTask task = taskStore.require(id);
    if (!Set.of(
            KnowledgeDocumentStatus.COMPLETED,
            KnowledgeDocumentStatus.FAILED,
            KnowledgeDocumentStatus.CANCELLED)
        .contains(task.getStatus())) {
      throw new IllegalStateException("当前任务仍在处理中，请等待完成或取消后再重新解析");
    }
    if (!Files.isRegularFile(task.getStoredPath())) {
      throw new IllegalStateException("原始上传文件不存在，无法重新解析");
    }
    graphCleaner.deleteDocument(task.getGraphSpace(), id.toString());
    chunkTaskStore.deleteForDocument(id.toString());
    task.resetForReparse();
    taskStore.save(task);
    coordinator.clear(id);
    ingestionRouter.process(task);
    return task;
  }

  public KnowledgeDocumentTask get(UUID id, Long userId) {
    return taskStore.require(id);
  }

  public void delete(UUID id, Long userId) {
    KnowledgeDocumentTask task = taskStore.require(id);
    if (task.getStatus() == KnowledgeDocumentStatus.DELETING) return;
    task.markDeleting();
    taskStore.save(task);
    coordinator.requestCancellation(id);
    deletionService.cleanup(id);
  }

  public KnowledgeDocumentTask cancel(UUID id, Long userId) {
    KnowledgeDocumentTask task = taskStore.require(id);
    if (task.getStatus() == KnowledgeDocumentStatus.CANCELLED) return task;
    if (task.getStatus() == KnowledgeDocumentStatus.COMPLETED
        || task.getStatus() == KnowledgeDocumentStatus.FAILED
        || task.getStatus() == KnowledgeDocumentStatus.DELETING) {
      throw new IllegalArgumentException("当前文档状态不能取消解析");
    }
    task.requestCancellation();
    taskStore.save(task);
    coordinator.requestCancellation(id);
    return task;
  }

  private void restoreCompletedTasks(Long userId) {
    graphRepository
        .listDocuments(userId)
        .forEach(
            document -> {
              if (taskStore.contains(document.id())) return;
              String extension = extension(document.fileName());
              Path storedPath =
                  uploadRoot
                      .resolve(String.valueOf(document.userId()))
                      .resolve(document.id() + (extension.isBlank() ? "" : "." + extension))
                      .normalize();
              ensureInsideUploadRoot(storedPath);
              taskStore.save(
                  KnowledgeDocumentTask.restored(
                      document.id(),
                      document.userId(),
                      document.fileName(),
                      document.contentType(),
                      document.size(),
                      storedPath,
                      document.chunks(),
                      document.entities(),
                      document.relations()));
            });
  }

  private void validate(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new IllegalArgumentException("请选择需要解析的文档");
    }
    if (file.getSize() > maxFileSize) {
      throw new IllegalArgumentException("单个文档不能超过 30 MB");
    }
    String name = safeOriginalName(file.getOriginalFilename());
    if (!ALLOWED_EXTENSIONS.contains(extension(name))) {
      throw new IllegalArgumentException("仅支持银行年报 PDF 文件");
    }
  }

  private String safeOriginalName(String originalName) {
    if (originalName == null || originalName.isBlank()) {
      throw new IllegalArgumentException("文档名称不能为空");
    }
    String normalized = originalName.replace('\\', '/');
    String name = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
    if (name.isBlank() || name.length() > 255) {
      throw new IllegalArgumentException("文档名称不合法");
    }
    return name;
  }

  private String extension(String name) {
    int separator = name.lastIndexOf('.');
    return separator < 0 ? "" : name.substring(separator + 1).toLowerCase(Locale.ROOT);
  }

  private void ensureInsideUploadRoot(Path path) {
    if (!path.startsWith(uploadRoot)) {
      throw new IllegalArgumentException("文档保存路径不合法");
    }
  }
}
