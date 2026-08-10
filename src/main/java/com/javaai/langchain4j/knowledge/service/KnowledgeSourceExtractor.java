/** 文件职责：从文段切片中抽离原文证据并生成规范化向量切片。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.knowledge.model.KnowledgeVectorSegment;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** 将“原文证据”保存到 source，并从用于向量化的正文中删除来源辅助字段。 */
@Component
public class KnowledgeSourceExtractor {
  private static final Pattern ORIGINAL_EVIDENCE =
      Pattern.compile("(?s)(?:^|\\n)\\s*原文证据\\s*[：:]\\s*(.+?)(?=\\n\\s*来源文件\\s*[：:]|\\z)");
  private static final List<Pattern> LEGACY_SOURCE_LINES =
      List.of(
          Pattern.compile("(?m)^\\s*来源\\s*[：:]\\s*(.+?)\\s*$"),
          Pattern.compile("(?m)^\\s*【来源】\\s*(.+?)\\s*$"),
          Pattern.compile("(?m)^\\s*\\[source]\\s*[：:]?\\s*(.+?)\\s*$", Pattern.CASE_INSENSITIVE),
          Pattern.compile("(?m)(?:^|\\s+)来源\\s*[：:]\\s*(.+?)\\s*$"),
          Pattern.compile("(?m)(?:^|\\s+)【来源】\\s*(.+?)\\s*$"));
  private static final Pattern AUXILIARY_LINE =
      Pattern.compile("(?m)^\\s*(?:来源文件|PDF页码|证据来源)\\s*[：:].*$(?:\\R)?");

  public KnowledgeVectorSegment extract(String id, String segmentText, String documentName) {
    if (segmentText == null || segmentText.isBlank()) {
      throw new IllegalArgumentException("待处理文段不能为空");
    }

    String body = segmentText.replace("\r\n", "\n");
    List<String> sources = new ArrayList<>();
    List<String> bodies = new ArrayList<>();
    for (String block : body.split("\\n\\s*\\n")) {
      String cleaned = extractBlock(block, sources);
      if (!cleaned.isBlank()) bodies.add(cleaned);
    }
    body = String.join("\n\n", bodies);

    String normalizedBody =
        body.replaceAll("(?m)^[ \\t]+$", "").replaceAll("\\n{3,}", "\\n\\n").trim();
    if (normalizedBody.isBlank()) {
      normalizedBody =
          documentName == null || documentName.isBlank() ? "文档片段" : documentName.trim();
    }
    return new KnowledgeVectorSegment(id, normalizedBody, String.join("；", sources), documentName);
  }

  private void addSource(List<String> sources, String value) {
    String source = value == null ? "" : value.trim();
    if (!source.isBlank() && !sources.contains(source)) sources.add(source);
  }

  private String extractBlock(String block, List<String> sources) {
    int sourceCount = sources.size();
    var evidenceMatcher = ORIGINAL_EVIDENCE.matcher(block);
    StringBuffer withoutEvidence = new StringBuffer();
    while (evidenceMatcher.find()) {
      addSource(sources, evidenceMatcher.group(1));
      evidenceMatcher.appendReplacement(withoutEvidence, "");
    }
    evidenceMatcher.appendTail(withoutEvidence);
    String cleaned = AUXILIARY_LINE.matcher(withoutEvidence.toString()).replaceAll("");
    if (sources.size() == sourceCount) {
      for (Pattern pattern : LEGACY_SOURCE_LINES) {
        var matcher = pattern.matcher(cleaned);
        StringBuffer remaining = new StringBuffer();
        while (matcher.find()) {
          addSource(sources, matcher.group(1));
          matcher.appendReplacement(remaining, "");
        }
        matcher.appendTail(remaining);
        cleaned = remaining.toString();
      }
    }
    return cleaned.trim();
  }
}
