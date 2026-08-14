package com.javaai.langchain4j.knowledge.ingestion;

import com.javaai.langchain4j.knowledge.llmwiki.extraction.*;
import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiPage;
import com.javaai.langchain4j.knowledge.llmwiki.graph.LlmWikiGraphRepository;
import com.javaai.langchain4j.knowledge.llmwiki.prompt.*;
import com.javaai.langchain4j.knowledge.llmwiki.vector.LlmWikiVectorIndexer;
import com.javaai.langchain4j.knowledge.model.*;
import com.javaai.langchain4j.knowledge.service.*;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Independent LLM-Wiki extraction pipeline that writes only its isolated Neo4j graph space. */
@Component
public class LlmWikiKnowledgeIngestionPipeline implements KnowledgeIngestionPipeline {
  public static final String ID = "llm-wiki";
  private static final Logger log = LoggerFactory.getLogger(LlmWikiKnowledgeIngestionPipeline.class);
  private final KnowledgeTaskStore tasks;
  private final KnowledgeTaskCoordinator coordinator;
  private final LlmWikiPdfReader pdfReader;
  private final LlmWikiPromptBundleLoader prompts;
  private final LlmWikiExtractionService extraction;
  private final LlmWikiFactStore facts;
  private final LlmWikiGraphRepository graph;
  private final LlmWikiVectorIndexer vectors;

  public LlmWikiKnowledgeIngestionPipeline(
      KnowledgeTaskStore tasks, KnowledgeTaskCoordinator coordinator, LlmWikiPdfReader pdfReader,
      LlmWikiPromptBundleLoader prompts, LlmWikiExtractionService extraction, LlmWikiFactStore facts,
      LlmWikiGraphRepository graph, LlmWikiVectorIndexer vectors) {
    this.tasks = tasks;
    this.coordinator = coordinator;
    this.pdfReader = pdfReader;
    this.prompts = prompts;
    this.extraction = extraction;
    this.facts = facts;
    this.graph = graph;
    this.vectors = vectors;
  }

  @Override public String id() { return ID; }

  @Override
  @Async("knowledgeTaskExecutor")
  public void process(KnowledgeDocumentTask submitted) {
    ReentrantLock lock = coordinator.lockFor(submitted.getId());
    lock.lock();
    KnowledgeDocumentTask task = submitted;
    try {
      task = tasks.find(submitted.getId()).orElse(null);
      if (task == null || task.getStatus() == KnowledgeDocumentStatus.DELETING) return;
      ensureActive(task);
      if (!Files.isRegularFile(task.getStoredPath())) throw new IllegalStateException("原始上传文件不存在");
      task.start();
      tasks.save(task);
      List<LlmWikiPage> pages = pdfReader.read(task.getStoredPath());
      ensureActive(task);
      LlmWikiPromptBundle bundle = prompts.load();
      int batches = Math.max(1, extraction.batchCount(pages.size()));
      task.beginExtraction(batches, 0);
      tasks.save(task);
      KnowledgeDocumentTask running = task;
      var extracted = extraction.extract(task.getFileName(), pages, bundle, completed -> {
        ensureActive(running);
        running.markCurrentChunk(completed);
        running.markChunkProcessed(completed, batches);
        tasks.save(running);
      });
      facts.replace(task.getId(), task.getUserId(), extracted, bundle.skillHash(), bundle.requirementsHash());
      task.beginGraphWrite();
      tasks.save(task);
      var stats = graph.replaceDocument(task, extracted, bundle.skillHash(), bundle.requirementsHash());
      var vectorStats = vectors.replace(task, extracted, bundle.skillHash(), bundle.requirementsHash());
      task.complete(batches, stats.facts(), stats.relations());
      tasks.save(task);
      log.info("LLM-Wiki限定信息提取完成: taskId={}, pages={}, facts={}, vectors={}, vectorAvailable={}",
          task.getId(), pages.size(), extracted.size(), vectorStats.indexed(), vectorStats.available());
    } catch (TaskCancelled cancelled) {
      KnowledgeDocumentTask current = tasks.find(submitted.getId()).orElse(null);
      if (current != null && current.getStatus() != KnowledgeDocumentStatus.DELETING) {
        current.cancel(); tasks.save(current);
      }
    } catch (Throwable error) {
      KnowledgeDocumentTask current = tasks.find(submitted.getId()).orElse(task);
      if (current.getStatus() != KnowledgeDocumentStatus.DELETING) {
        current.fail(message(error)); tasks.save(current);
      }
      log.error("LLM-Wiki文档提取失败: taskId={}", submitted.getId(), error);
    } finally {
      lock.unlock();
      coordinator.clear(submitted.getId());
    }
  }

  private void ensureActive(KnowledgeDocumentTask task) {
    if (coordinator.isCancellationRequested(task.getId())
        || task.getStatus() == KnowledgeDocumentStatus.CANCELLING
        || task.getStatus() == KnowledgeDocumentStatus.CANCELLED
        || task.getStatus() == KnowledgeDocumentStatus.DELETING) throw new TaskCancelled();
  }

  private String message(Throwable error) {
    Throwable current = error;
    while (current.getCause() != null) current = current.getCause();
    String value = current.getMessage();
    return value == null || value.isBlank() ? error.getClass().getSimpleName() : value.substring(0, Math.min(500, value.length()));
  }

  private static final class TaskCancelled extends RuntimeException {}
}
