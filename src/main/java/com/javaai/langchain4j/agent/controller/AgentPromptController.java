/** 文件职责：统一提供 Prompt 目录、版本发布、使用统计和治理接口。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.prompt.BankAgentPromptService;
import com.javaai.langchain4j.prompt.PromptDescriptor;
import com.javaai.langchain4j.prompt.PromptGovernanceEntry;
import com.javaai.langchain4j.prompt.PromptGovernanceService;
import com.javaai.langchain4j.prompt.PromptRegistry;
import com.javaai.langchain4j.prompt.PromptRelease;
import com.javaai.langchain4j.prompt.PromptReleaseRequest;
import com.javaai.langchain4j.prompt.PromptReleaseService;
import com.javaai.langchain4j.prompt.PromptUsage;
import com.javaai.langchain4j.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/agent/prompts")
@Tag(name = "Prompt 管理", description = "查询、发布、激活、回滚和治理 Prompt 版本")
public class AgentPromptController {
  private final BankAgentPromptService prompts;
  private final PromptReleaseService releases;
  private final PromptRegistry registry;
  private final PromptGovernanceService governance;

  public AgentPromptController(
      BankAgentPromptService prompts,
      PromptReleaseService releases,
      PromptRegistry registry,
      PromptGovernanceService governance) {
    this.prompts = prompts;
    this.releases = releases;
    this.registry = registry;
    this.governance = governance;
  }

  /** 查询当前运行时启用的 Prompt 模块及其版本信息。 */
  @Operation(summary = "查询当前 Prompt 模块")
  @GetMapping("/active")
  public ApiResponse<List<PromptDescriptor>> active() {
    return ApiResponse.success("获取当前 Prompt 模块成功", prompts.activeModules());
  }

  /** 按 Prompt ID 筛选并查询已创建的 Prompt 发布版本。 */
  @Operation(summary = "查询 Prompt 版本列表")
  @GetMapping("/releases")
  public ApiResponse<List<PromptRelease>> list(
      @RequestParam(name = "promptId", required = false) String promptId) {
    return ApiResponse.success("获取 Prompt 版本成功", releases.list(promptId));
  }

  /** 创建一个待审核或待激活的 Prompt 候选版本。 */
  @Operation(summary = "创建 Prompt 候选版本")
  @PostMapping("/releases")
  public ApiResponse<PromptRelease> create(
      @RequestBody PromptReleaseRequest request, @AuthenticationPrincipal User user) {
    registry.descriptor(request.promptId());
    return ApiResponse.success("Prompt 候选版本已创建", releases.create(request, user.getId()));
  }

  /** 查询各 Prompt 在运行时的实际使用情况。 */
  @Operation(summary = "查询 Prompt 使用情况")
  @GetMapping("/releases/usage")
  public ApiResponse<List<PromptUsage>> usage() {
    return ApiResponse.success("Prompt runtime usage", registry.usage());
  }

  /** 查询 Prompt 治理目录及版本管理状态。 */
  @Operation(summary = "查询 Prompt 治理目录")
  @GetMapping("/releases/governance")
  public ApiResponse<List<PromptGovernanceEntry>> governance() {
    return ApiResponse.success("Prompt governance catalog", governance.catalog());
  }

  /** 将指定 Prompt 版本切换为活动版本。 */
  @Operation(summary = "激活 Prompt 版本")
  @PostMapping("/releases/{promptId}/{version}/activate")
  public ApiResponse<PromptRelease> activate(
      @PathVariable("promptId") String promptId, @PathVariable("version") String version) {
    return ApiResponse.success("Prompt 版本已激活", releases.activate(promptId, version));
  }

  /** 将当前 Prompt 回滚到指定的历史版本。 */
  @Operation(summary = "回滚 Prompt 版本")
  @PostMapping("/releases/{promptId}/{version}/rollback")
  public ApiResponse<PromptRelease> rollback(
      @PathVariable("promptId") String promptId, @PathVariable("version") String version) {
    return ApiResponse.success("Prompt 已回滚到指定版本", releases.rollback(promptId, version));
  }
}
