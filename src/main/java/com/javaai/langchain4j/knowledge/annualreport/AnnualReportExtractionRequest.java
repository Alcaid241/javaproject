package com.javaai.langchain4j.knowledge.annualreport;

import com.javaai.langchain4j.knowledge.model.KnowledgeDocumentTask;
import java.net.URI;
import java.util.UUID;

/** Stable input contract shared by every annual-report extraction provider. */
public record AnnualReportExtractionRequest(
    UUID documentId, Long userId, String fileName, String contentType, URI fileUri) {

  public static AnnualReportExtractionRequest from(KnowledgeDocumentTask document) {
    if (document == null) throw new IllegalArgumentException("年报提取请求不能为空");
    return new AnnualReportExtractionRequest(
        document.getId(),
        document.getUserId(),
        document.getFileName(),
        document.getContentType(),
        document.getStoredPath().toUri());
  }
}
