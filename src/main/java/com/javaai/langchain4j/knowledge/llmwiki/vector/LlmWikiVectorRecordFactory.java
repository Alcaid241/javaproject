package com.javaai.langchain4j.knowledge.llmwiki.vector;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiExtractedFact;
import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Builds self-describing, page-addressable vector records from validated LLM-Wiki facts. */
@Component
public class LlmWikiVectorRecordFactory {

  public VectorRecord create(
      KnowledgeDocumentTask task,
      LlmWikiExtractedFact fact,
      String skillHash,
      String requirementsHash) {
    String id = stableId(task.getId().toString(), fact);
    String tableHeader = "项目[" + safe(fact.metricName()) + "] | 年度[" + value(fact.reportYear()) + "]";
    String text = """
        文档：%s
        表格：年度报告指标证据
        银行：%s
        报告年度：%s
        指标编码：%s
        标准指标：%s
        原文指标：%s
        表头对应：%s
        数值：%s
        单位：%s
        统计口径：%s
        PDF页码：%s
        原文证据：%s
        """.formatted(
            task.getFileName(), safe(fact.bank()), value(fact.reportYear()),
            safe(fact.metricCode()), safe(fact.canonicalName()), safe(fact.metricName()),
            tableHeader, safe(fact.value()), safe(fact.unit()), safe(fact.scope()),
            value(fact.page()), safe(fact.evidence())).trim();

    Map<String, String> values = new LinkedHashMap<>();
    values.put("source", safe(fact.evidence()));
    values.put("document_name", task.getFileName());
    values.put("document_id", task.getId().toString());
    values.put("graph_space", task.getGraphSpace());
    values.put("bank", safe(fact.bank()));
    values.put("report_year", value(fact.reportYear()));
    values.put("metric_code", safe(fact.metricCode()));
    values.put("metric_name", safe(fact.metricName()));
    values.put("canonical_name", safe(fact.canonicalName()));
    values.put("scope", safe(fact.scope()));
    values.put("raw_value", safe(fact.value()));
    values.put("unit", safe(fact.unit()));
    values.put("page", value(fact.page()));
    values.put("table_header", tableHeader);
    values.put("skill_hash", safe(skillHash));
    values.put("requirements_hash", safe(requirementsHash));
    return new VectorRecord(id, TextSegment.from(text, Metadata.from(values)));
  }

  private String stableId(String documentId, LlmWikiExtractedFact fact) {
    String key = String.join("|", documentId, safe(fact.bank()), safe(fact.metricCode()),
        value(fact.reportYear()), safe(fact.scope()), value(fact.page()));
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(("llm-wiki-vector:" + key).getBytes(StandardCharsets.UTF_8)));
    } catch (Exception error) {
      throw new IllegalStateException("无法生成LLM-Wiki向量标识", error);
    }
  }

  private String safe(String value) { return value == null ? "" : value.trim(); }
  private String value(Object value) { return value == null ? "" : String.valueOf(value); }

  public record VectorRecord(String id, TextSegment segment) {}
}
