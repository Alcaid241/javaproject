/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.knowledge.controller;

import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.knowledge.dto.KnowledgeDocumentResponse;
import com.javaai.langchain4j.knowledge.dto.KnowledgeGraphVisualizationResponse;
import com.javaai.langchain4j.knowledge.service.KnowledgeDocumentService;
import com.javaai.langchain4j.knowledge.visualization.KnowledgeGraphVisualizationRouter;
import com.javaai.langchain4j.knowledge.service.KnowledgeGraphNodeDeletionService;
import com.javaai.langchain4j.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "知识文档", description = "上传、查询、删除和重新处理知识文档及其知识图谱")
public class KnowledgeDocumentController {

  private final KnowledgeDocumentService documentService;
  private final KnowledgeGraphVisualizationRouter visualizationService;
  private final KnowledgeGraphNodeDeletionService nodeDeletionService;

  public KnowledgeDocumentController(
      KnowledgeDocumentService documentService,
      KnowledgeGraphVisualizationRouter visualizationService,
      KnowledgeGraphNodeDeletionService nodeDeletionService) {
    this.documentService = documentService;
    this.visualizationService = visualizationService;
    this.nodeDeletionService = nodeDeletionService;
  }

  /** 查询当前用户知识文档形成的可视化知识图谱，可按文档过滤。 */
  @Operation(summary = "查询知识图谱")
  @GetMapping("/graph")
  public ApiResponse<KnowledgeGraphVisualizationResponse> graph(
      @RequestParam(name = "documentId", required = false) UUID documentId,
      @AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", visualizationService.getGraph(user.getId(), documentId));
  }

  /** 删除当前用户知识图谱中的指定节点。 */
  @Operation(summary = "删除知识图谱节点")
  @DeleteMapping("/graph/nodes")
  public ApiResponse<Void> deleteGraphNode(
      @RequestParam("nodeId") String nodeId,
      @RequestParam("nodeType") String nodeType,
      @AuthenticationPrincipal User user) {
    nodeDeletionService.delete(user.getId(), nodeId, nodeType);
    return ApiResponse.success("节点已删除", null);
  }

  /** 上传知识文档并提交到异步解析队列。 */
  @Operation(summary = "上传知识文档")
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ApiResponse<KnowledgeDocumentResponse> upload(
      @RequestPart("file") MultipartFile file, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "文档已进入解析队列", KnowledgeDocumentResponse.from(documentService.upload(file, user.getId())));
  }

  /** 查询当前用户上传的全部知识文档。 */
  @Operation(summary = "查询知识文档列表")
  @GetMapping
  public ApiResponse<List<KnowledgeDocumentResponse>> list(@AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "获取成功",
        documentService.list(user.getId()).stream().map(KnowledgeDocumentResponse::from).toList());
  }

  /** 查询当前用户拥有的指定知识文档及其处理状态。 */
  @Operation(summary = "查询知识文档详情")
  @GetMapping("/{documentId}")
  public ApiResponse<KnowledgeDocumentResponse> get(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "获取成功", KnowledgeDocumentResponse.from(documentService.get(documentId, user.getId())));
  }

  /** 删除指定知识文档及其关联的知识数据。 */
  @Operation(summary = "删除知识文档")
  @DeleteMapping("/{documentId}")
  public ApiResponse<Void> delete(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    documentService.delete(documentId, user.getId());
    return ApiResponse.success("删除成功", null);
  }

  /** 请求取消指定知识文档当前正在执行的解析任务。 */
  @Operation(summary = "取消文档解析")
  @PostMapping("/{documentId}/cancel")
  public ApiResponse<KnowledgeDocumentResponse> cancel(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "取消请求已提交",
        KnowledgeDocumentResponse.from(documentService.cancel(documentId, user.getId())));
  }

  /** 使用当前最新解析规则重新处理指定知识文档。 */
  @Operation(summary = "重新解析知识文档")
  @PostMapping("/{documentId}/reparse")
  public ApiResponse<KnowledgeDocumentResponse> reparse(
      @PathVariable("documentId") UUID documentId, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "已按最新规则进入重新解析队列",
        KnowledgeDocumentResponse.from(documentService.reparse(documentId, user.getId())));
  }
}
