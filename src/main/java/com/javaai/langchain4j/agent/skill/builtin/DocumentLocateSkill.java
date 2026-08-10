/** 文件职责：定义或实现可由 Agent 编排器调度的领域技能。 */
package com.javaai.langchain4j.agent.skill.builtin;

import com.javaai.langchain4j.agent.planning.AtomicTask;
import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentStatus;
import com.javaai.langchain4j.knowledge.service.KnowledgeDocumentService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class DocumentLocateSkill implements AgentSkill {
  private final KnowledgeDocumentService documentService;

  public DocumentLocateSkill(KnowledgeDocumentService documentService) {
    this.documentService = documentService;
  }

  public String id() {
    return "knowledge.document.locate";
  }

  public String description() {
    return "列出当前用户已有图谱证据的来源文档，包括正在解析但已有成功分段的文档";
  }

  public TaskType taskType() {
    return TaskType.DOCUMENT_LOCATE;
  }

  public SkillResult execute(AtomicTask task, SkillContext context) {
    try {
      List<Map<String, Object>> documents =
          documentService.list(context.userId()).stream()
              .filter(
                  item ->
                      item.getStatus() == KnowledgeDocumentStatus.COMPLETED
                          || ((item.getStatus() == KnowledgeDocumentStatus.EXTRACTING
                                  || item.getStatus() == KnowledgeDocumentStatus.WRITING_GRAPH)
                              && item.getProcessedChunks() > 0))
              .map(
                  item -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("id", item.getId().toString());
                    value.put("name", item.getFileName());
                    value.put("chunks", item.getChunks());
                    value.put("processedChunks", item.getProcessedChunks());
                    value.put("entities", item.getEntities());
                    value.put("relations", item.getRelations());
                    value.put("status", item.getStatus().name());
                    value.put("partial", item.getStatus() != KnowledgeDocumentStatus.COMPLETED);
                    return value;
                  })
              .toList();
      return SkillResult.success(
          "找到 " + documents.size() + " 份已有图谱证据的来源文档",
          Map.of("documents", documents),
          documents.stream().map(item -> String.valueOf(item.get("name"))).toList());
    } catch (Exception exception) {
      return SkillResult.failure(exception.getMessage(), true);
    }
  }
}
