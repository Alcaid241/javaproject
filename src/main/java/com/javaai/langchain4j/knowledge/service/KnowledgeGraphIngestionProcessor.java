/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.annualreport.AnnualReportExtractionRequest;
import com.javaai.langchain4j.knowledge.annualreport.AnnualReportExtractionResult;
import com.javaai.langchain4j.knowledge.annualreport.AnnualReportExtractionSelector;
import com.javaai.langchain4j.knowledge.annualreport.AnnualReportMetricCandidateStore;
import com.javaai.langchain4j.knowledge.annualreport.ValidatedMetricCandidate;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.knowledge.model.ExtractedMetricValue;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentStatus;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import com.javaai.langchain4j.knowledge.repository.KnowledgeGraphRepository;
import dev.langchain4j.data.segment.TextSegment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionService;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 将预处理后的文档内容转换为知识图谱和可检索向量的入库处理器。
 *
 * <p>该处理器协调分块、结构化抽取、证据校验、Neo4j 写入和向量索引，并持续更新任务进度。 任一阶段失败时由上层任务协调器负责记录最终状态。
 */
@Service
public class KnowledgeGraphIngestionProcessor {

  /** 仅在本处理器内部用于中断异步解析流程。 */
  private static final class TaskCancelledException extends RuntimeException {
    private TaskCancelledException() {
      super("知识文档解析已取消");
    }
  }

  private static final Logger log = LoggerFactory.getLogger(KnowledgeGraphIngestionProcessor.class);

  private final KnowledgeGraphRepository graphRepository;
  private final KnowledgeTaskStore taskStore;
  private final KnowledgeChunkTaskStore chunkTaskStore;
  private final KnowledgeTaskCoordinator coordinator;
  private final MetricDictionary metricDictionary;
  private final Executor chunkExecutor;
  private final int chunkConcurrency;
  private final int chunkMaxRetries;
  private final KnowledgeVectorIndexer vectorIndexer;
  private final KnowledgeSourceExtractor sourceExtractor;
  private final KnowledgeVectorIdGenerator vectorIdGenerator;
  private final AnnualReportExtractionSelector annualReportExtractor;
  private final AnnualReportMetricCandidateStore metricCandidateStore;

  public KnowledgeGraphIngestionProcessor(
      KnowledgeGraphRepository graphRepository,
      KnowledgeTaskStore taskStore,
      KnowledgeChunkTaskStore chunkTaskStore,
      KnowledgeTaskCoordinator coordinator,
      MetricDictionary metricDictionary,
      @Qualifier("knowledgeChunkExecutor") Executor chunkExecutor,
      KnowledgeVectorIndexer vectorIndexer,
      KnowledgeSourceExtractor sourceExtractor,
      KnowledgeVectorIdGenerator vectorIdGenerator,
      AnnualReportExtractionSelector annualReportExtractor,
      AnnualReportMetricCandidateStore metricCandidateStore,
      @Value("${knowledge.graph.chunk-concurrency:3}") int chunkConcurrency,
      @Value("${knowledge.graph.chunk-max-retries:1}") int chunkMaxRetries) {
    this.graphRepository = graphRepository;
    this.taskStore = taskStore;
    this.chunkTaskStore = chunkTaskStore;
    this.coordinator = coordinator;
    this.metricDictionary = metricDictionary;
    this.chunkExecutor = chunkExecutor;
    this.vectorIndexer = vectorIndexer;
    this.sourceExtractor = sourceExtractor;
    this.vectorIdGenerator = vectorIdGenerator;
    this.annualReportExtractor = annualReportExtractor;
    this.metricCandidateStore = metricCandidateStore;
    this.chunkConcurrency = Math.max(1, Math.min(chunkConcurrency, 3));
    this.chunkMaxRetries = Math.max(0, Math.min(chunkMaxRetries, 2));
  }

  @Async("knowledgeTaskExecutor")
  public void process(KnowledgeDocumentTask submittedTask) {
    ReentrantLock taskLock = coordinator.lockFor(submittedTask.getId());
    taskLock.lock();
    KnowledgeDocumentTask task = submittedTask;
    try {
      task = taskStore.find(submittedTask.getId()).orElse(null);
      if (task == null || task.getStatus() == KnowledgeDocumentStatus.DELETING) return;
      if (task.getStatus() == KnowledgeDocumentStatus.CANCELLING
          || task.getStatus() == KnowledgeDocumentStatus.CANCELLED) {
        if (task.getStatus() == KnowledgeDocumentStatus.CANCELLING) {
          task.cancel();
          taskStore.save(task);
        }
        return;
      }
      if (!Files.isRegularFile(task.getStoredPath())) {
        throw new IllegalStateException("原始上传文件不存在，无法恢复解析任务");
      }

      task.start();
      taskStore.save(task);
      String documentId = task.getId().toString();
      log.info(
          "开始解析知识文档: taskId={}, fileName={}, size={}",
          task.getId(),
          task.getFileName(),
          task.getSize());

      prepareAnnualReport(task);
      task.updateProgress(12);
      taskStore.save(task);

      KnowledgeDocumentTask currentTask = task;
      List<TextSegment> segments =
          metricCandidateStore.vectorEligible(task.getId()).stream()
              .map(candidate -> TextSegment.from(metricVectorText(currentTask, candidate)))
              .toList();
      if (segments.isEmpty()) {
        throw new IllegalArgumentException("文档没有可解析的文本内容");
      }

      graphRepository.mergeDocument(
          documentId, task.getUserId(), task.getFileName(), task.getContentType(), task.getSize());

      Set<Integer> completedIndexes = chunkTaskStore.completedIndexes(documentId);
      task.beginExtraction(segments.size(), completedIndexes.size());
      taskStore.save(task);
      log.info(
          "年报目标章节指标证据准备完成: taskId={}, evidenceSegments={}",
          task.getId(),
          segments.size());
      log.info(
          "开始抽取目标章节分段: taskId={}, totalChunks={}, resumedChunks={}",
          task.getId(),
          segments.size(),
          completedIndexes.size());

      processChunksConcurrently(task, documentId, segments, completedIndexes);
      persistValidatedMetricCandidates(task, documentId);
      ensureNotCancelled(task.getId());
      task.beginGraphWrite();
      taskStore.save(task);
      KnowledgeGraphRepository.DocumentStats stats = graphRepository.documentStats(documentId);
      task.complete(stats.chunks(), stats.entities(), stats.relations());
      taskStore.save(task);
      log.info(
          "知识文档解析完成: taskId={}, chunks={}, entities={}, relations={}",
          task.getId(),
          stats.chunks(),
          stats.entities(),
          stats.relations());
    } catch (TaskCancelledException cancelled) {
      KnowledgeDocumentTask current = taskStore.find(submittedTask.getId()).orElse(null);
      if (current != null && current.getStatus() != KnowledgeDocumentStatus.DELETING) {
        current.cancel();
        taskStore.save(current);
      }
      log.info("知识文档解析已取消: taskId={}", submittedTask.getId());
    } catch (Throwable throwable) {
      String message = readableMessage(throwable);
      KnowledgeDocumentTask current = taskStore.find(submittedTask.getId()).orElse(task);
      if (current.getStatus() != KnowledgeDocumentStatus.DELETING) {
        current.fail(message);
        taskStore.save(current);
      }
      log.error(
          "知识文档解析失败: taskId={}, fileName={}, error={}",
          submittedTask.getId(),
          submittedTask.getFileName(),
          message,
          throwable);
    } finally {
      taskLock.unlock();
      coordinator.clear(submittedTask.getId());
    }
  }

  private void ensureNotCancelled(UUID taskId) {
    if (coordinator.isCancellationRequested(taskId)) {
      throw new TaskCancelledException();
    }
    KnowledgeDocumentStatus status =
        taskStore
            .find(taskId)
            .map(KnowledgeDocumentTask::getStatus)
            .orElse(KnowledgeDocumentStatus.CANCELLED);
    if (status == KnowledgeDocumentStatus.CANCELLING
        || status == KnowledgeDocumentStatus.CANCELLED
        || status == KnowledgeDocumentStatus.DELETING) {
      throw new TaskCancelledException();
    }
  }

  private void processChunksConcurrently(
      KnowledgeDocumentTask task,
      String documentId,
      List<TextSegment> segments,
      Set<Integer> completedIndexes)
      throws Exception {
    List<Integer> pending = new java.util.ArrayList<>();
    for (int index = 0; index < segments.size(); index++) {
      if (!completedIndexes.contains(index)) pending.add(index);
    }
    CompletionService<ChunkResult> completion = new ExecutorCompletionService<>(chunkExecutor);
    int submitted = 0;
    int active = 0;
    int finished = completedIndexes.size();
    String firstError = null;

    while (submitted < pending.size() || active > 0) {
      ensureNotCancelled(task.getId());
      while (submitted < pending.size() && active < chunkConcurrency) {
        int index = pending.get(submitted++);
        completion.submit(() -> processSingleChunk(task, documentId, index, segments.get(index)));
        active++;
      }
      ChunkResult result = completion.take().get();
      active--;
      task.markCurrentChunk(result.index() + 1);
      if (result.success()) {
        finished++;
        completedIndexes.add(result.index());
        task.markChunkProcessed(finished, segments.size());
      } else if (firstError == null) {
        firstError =
            "第 " + (result.index() + 1) + "/" + segments.size() + " 段处理失败：" + result.error();
      }
      taskStore.save(task);
    }
    if (firstError != null) throw new IllegalStateException(firstError + "；已成功分段将在恢复时跳过");
  }

  private ChunkResult processSingleChunk(
      KnowledgeDocumentTask task, String documentId, int index, TextSegment segment) {
    long started = System.nanoTime();
    String chunkId = documentId + ":" + index;
    Throwable last = null;
    for (int attempt = 1; attempt <= chunkMaxRetries + 1; attempt++) {
      try {
        ensureNotCancelled(task.getId());
        chunkTaskStore.markRunning(documentId, index, attempt);
        graphRepository.mergeChunk(documentId, chunkId, index, segment.text());
        String vectorId = vectorIdGenerator.generate(task.getFileName(), chunkId, segment.text());
        boolean vectorIndexed =
            vectorIndexer.index(
                sourceExtractor.extract(vectorId, segment.text(), task.getFileName()));
        long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        chunkTaskStore.markCompleted(documentId, index, attempt, duration);
        log.info(
            "年报指标证据切片入库完成: taskId={}, chunk={}/{}, vectorIndexed={}, durationMs={}",
            task.getId(),
            index + 1,
            task.getChunks(),
            vectorIndexed,
            duration);
        return new ChunkResult(index, true, null);
      } catch (Throwable error) {
        last = error;
        log.warn(
            "知识分段处理重试: taskId={}, chunk={}/{}, attempt={}/{}, reason={}",
            task.getId(),
            index + 1,
            task.getChunks(),
            attempt,
            chunkMaxRetries + 1,
            readableMessage(error));
      }
    }
    long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    String error = readableMessage(last);
    chunkTaskStore.markFailed(documentId, index, chunkMaxRetries + 1, duration, error);
    log.error(
        "知识分段处理失败: taskId={}, chunk={}/{}, durationMs={}, error={}",
        task.getId(),
        index + 1,
        task.getChunks(),
        duration,
        error);
    return new ChunkResult(index, false, error);
  }

  private record ChunkResult(int index, boolean success, String error) {}

  /** 将 Python 已验证指标直接写图，不再经过通用实体抽取模型。 */
  private void persistValidatedMetricCandidates(KnowledgeDocumentTask task, String documentId) {
      List<ValidatedMetricCandidate> candidates =
        metricCandidateStore.vectorEligible(task.getId());
    String bankName = bankName(task.getFileName());
    int written = 0;
    for (int index = 0; index < candidates.size(); index++) {
      var candidate = candidates.get(index);
      if (candidate.status()
          != ValidatedMetricCandidate.Status.VALID) continue;
      var definition = metricDictionary.findByCode(candidate.metricCode()).orElse(null);
      if (definition == null || candidate.normalizedValue() == null) continue;
      String evidenceChunkId = documentId + ":" + index;
      var value =
          new ExtractedMetricValue(
              bankName,
              candidate.reportYear(),
              definition.canonicalName(),
              candidate.rawValue(),
              candidate.normalizedValue().doubleValue(),
              candidate.normalizedUnit(),
              candidate.scope(),
              "PDF第" + candidate.page() + "页：" + candidate.evidence(),
              1.0);
      String valueId =
          stableId(
              "validated-metric-value:"
                  + documentId
                  + ":"
                  + bankName
                  + ":"
                  + candidate.reportYear()
                  + ":"
                  + candidate.metricCode()
                  + ":"
                  + candidate.scope()
                  + ":"
                  + candidate.qualifier()
                  + ":"
                  + candidate.periodType()
                  + ":"
                  + candidate.normalizedValue().stripTrailingZeros().toPlainString()
                  + ":"
                  + stableId(candidate.evidence()));
      graphRepository.mergeValidatedBankMetric(
          stableId("bank:" + bankName),
          stableId("period:" + candidate.reportYear()),
          valueId,
          value,
          definition,
          candidate,
          task.getUserId(),
          documentId,
          evidenceChunkId);
      if (!graphRepository.metricValueExists(valueId)) {
        throw new IllegalStateException("MetricValue写入后关系链校验失败: " + candidate.metricCode());
      }
      written++;
    }
    log.info("Python指标候选直接写图完成: taskId={}, written={}", task.getId(), written);
  }

  private String bankName(String fileName) {
    return fileName
        .replaceFirst("(?i)\\.pdf$", "")
        .replaceFirst("[：:]?\\s*20\\d{2}年.*$", "")
        .trim();
  }

  private String metricVectorText(
      KnowledgeDocumentTask task,
      ValidatedMetricCandidate candidate) {
    return "来源文件: "
        + task.getFileName()
        + "\nPDF页码: "
        + candidate.page()
        + "\n报告年度: "
        + candidate.reportYear()
        + "\n指标代码: "
        + candidate.metricCode()
        + "\n指标名称: "
        + candidate.metricName()
        + "\n标准化数值: "
        + candidate.normalizedValue()
        + candidate.normalizedUnit()
        + "\n统计口径: "
        + candidate.scope()
        + "\n数值类型: "
        + candidate.valueType()
        + "\n指标限定: "
        + candidate.qualifier()
        + "\n期间类型: "
        + candidate.periodType()
        + "\n绑定状态: "
        + candidate.bindingStatus()
        + "\n校验状态: "
        + candidate.status().name()
        + "\n不确定原因: "
        + (candidate.issues().isEmpty() ? "无" : String.join("；", candidate.issues()))
        + "\n证据来源: "
        + candidate.evidenceSource()
        + "\n原文证据: "
        + candidate.evidence();
  }

  private void prepareAnnualReport(KnowledgeDocumentTask task) {
    AnnualReportExtractionResult result =
        annualReportExtractor.extract(AnnualReportExtractionRequest.from(task));
    metricCandidateStore.replace(task.getId(), task.getUserId(), result.candidates());
    if (result.candidates().stream()
        .noneMatch(
            candidate ->
                candidate.status()
                    == ValidatedMetricCandidate.Status.VALID)) {
      throw new IllegalStateException("年报提取方案未返回可写入图谱的有效指标");
    }
    log.info(
        "银行年报提取完成: taskId={}, providerId={}, providerVersion={}, candidates={}, metadata={}",
        task.getId(),
        result.providerId(),
        result.providerVersion(),
        result.candidates().size(),
        result.metadata());
  }

  private String stableId(String normalized) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(normalized.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception exception) {
      throw new IllegalStateException("无法生成实体标识", exception);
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
