/** 文件职责：提供历史 Pinecone 向量重建的批次和全量执行接口。 */
package com.javaai.langchain4j.knowledge.controller;

import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.knowledge.dto.VectorMigrationResult;
import com.javaai.langchain4j.knowledge.service.KnowledgeVectorMigrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/knowledge/vector-migrations")
@Tag(name = "知识向量迁移", description = "将历史知识数据分批或全量重建到当前向量存储")
public class KnowledgeVectorMigrationController {

  private final KnowledgeVectorMigrationService migrationService;

  public KnowledgeVectorMigrationController(KnowledgeVectorMigrationService migrationService) {
    this.migrationService = migrationService;
  }

  /** 按偏移量和批次大小迁移一批历史知识向量。 */
  @Operation(summary = "分批迁移历史知识向量")
  @PostMapping("/batch")
  public ApiResponse<VectorMigrationResult> migrateBatch(
      @RequestHeader(name = HttpHeaders.AUTHORIZATION) String authorization,
      @RequestParam(name = "offset", defaultValue = "0") int offset,
      @RequestParam(name = "limit", defaultValue = "50") int limit) {
    return ApiResponse.success("历史向量批次迁移完成", migrationService.migrateBatch(offset, limit));
  }

  /** 连续执行所有批次，完成全部历史知识向量迁移。 */
  @Operation(summary = "全量迁移历史知识向量")
  @PostMapping("/all")
  public ApiResponse<VectorMigrationResult> migrateAll(
      @RequestHeader(name = HttpHeaders.AUTHORIZATION) String authorization) {
    return ApiResponse.success("历史向量全量迁移完成", migrationService.migrateAll());
  }
}
