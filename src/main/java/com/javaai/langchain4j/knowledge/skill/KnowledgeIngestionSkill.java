/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.knowledge.skill;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.util.Optional;

/**
 * Pluggable document parsing workflow selected during knowledge-document ingestion.
 *
 * <p>Extensions may be supplied by an application or an external jar as ordinary Spring beans. The
 * registry evaluates them by descending {@link #priority()} and then by {@link #id()} for stable
 * ordering.
 */
public interface KnowledgeIngestionSkill {
  String id();

  /** Higher values are considered first when more than one parser supports a document. */
  default int priority() {
    return 0;
  }

  boolean supports(KnowledgeDocumentTask document);

  Optional<PreparedIngestionDocument> execute(KnowledgeDocumentTask document);
}
