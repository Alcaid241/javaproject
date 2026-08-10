/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.knowledge.controller;

import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.knowledge.dto.KnowledgeDocumentResponse;
import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import com.javaai.langchain4j.knowledge.service.KnowledgeDocumentService;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphVisualizationService;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphNodeDeletionService;
import com.javaai.langchain4j.user.entity.User;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/knowledge/documents")
public class KnowledgeDocumentController {

  private final KnowledgeDocumentService documentService;
  private final KnowledgeGraphVisualizationService visualizationService;
  private final KnowledgeGraphNodeDeletionService nodeDeletionService;

  public KnowledgeDocumentController(
      KnowledgeDocumentService documentService,
      KnowledgeGraphVisualizationService visualizationService,
      KnowledgeGraphNodeDeletionService nodeDeletionService) {
    this.documentService = documentService;
    this.visualizationService = visualizationService;
    this.nodeDeletionService = nodeDeletionService;
  }

  @GetMapping("/graph")
  public ApiResponse<KnowledgeGraphVisualizationResponse> graph(
      @RequestParam(name = "documentId", required = false) UUID documentId,
      @AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", visualizationService.getGraph(user.getId(), documentId));
  }

  @DeleteMapping("/graph/nodes")
  public ApiResponse<Void> deleteGraphNode(
      @RequestParam("nodeId") String nodeId,
      @RequestParam("nodeType") String nodeType,
      @AuthenticationPrincipal User user) {
    nodeDeletionService.delete(user.getId(), nodeId, nodeType);
    return ApiResponse.success("节点已删除", null);
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ApiResponse<KnowledgeDocumentResponse> upload(
      @RequestPart("file") MultipartFile file, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "文档已进入解析队列", KnowledgeDocumentResponse.from(documentService.upload(file, user.getId())));
  }

  @GetMapping
  public ApiResponse<List<KnowledgeDocumentResponse>> list(@AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "获取成功",
        documentService.list(user.getId()).stream().map(KnowledgeDocumentResponse::from).toList());
  }

  @GetMapping("/{documentId}")
  public ApiResponse<KnowledgeDocumentResponse> get(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "获取成功", KnowledgeDocumentResponse.from(documentService.get(documentId, user.getId())));
  }

  @DeleteMapping("/{documentId}")
  public ApiResponse<Void> delete(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    documentService.delete(documentId, user.getId());
    return ApiResponse.success("删除成功", null);
  }

  @PostMapping("/{documentId}/cancel")
  public ApiResponse<KnowledgeDocumentResponse> cancel(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "取消请求已提交",
        KnowledgeDocumentResponse.from(documentService.cancel(documentId, user.getId())));
  }

  @PostMapping("/{documentId}/reparse")
  public ApiResponse<KnowledgeDocumentResponse> reparse(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "已按最新规则进入重新解析队列",
        KnowledgeDocumentResponse.from(documentService.reparse(documentId, user.getId())));
  }
}
