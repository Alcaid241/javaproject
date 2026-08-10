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

  @GetMapping("/active")
  public ApiResponse<List<PromptDescriptor>> active() {
    return ApiResponse.success("获取当前 Prompt 模块成功", prompts.activeModules());
  }

  @GetMapping("/releases")
  public ApiResponse<List<PromptRelease>> list(
      @RequestParam(name = "promptId", required = false) String promptId) {
    return ApiResponse.success("获取 Prompt 版本成功", releases.list(promptId));
  }

  @PostMapping("/releases")
  public ApiResponse<PromptRelease> create(
      @RequestBody PromptReleaseRequest request, @AuthenticationPrincipal User user) {
    registry.descriptor(request.promptId());
    return ApiResponse.success("Prompt 候选版本已创建", releases.create(request, user.getId()));
  }

  @GetMapping("/releases/usage")
  public ApiResponse<List<PromptUsage>> usage() {
    return ApiResponse.success("Prompt runtime usage", registry.usage());
  }

  @GetMapping("/releases/governance")
  public ApiResponse<List<PromptGovernanceEntry>> governance() {
    return ApiResponse.success("Prompt governance catalog", governance.catalog());
  }

  @PostMapping("/releases/{promptId}/{version}/activate")
  public ApiResponse<PromptRelease> activate(
      @PathVariable("promptId") String promptId, @PathVariable("version") String version) {
    return ApiResponse.success("Prompt 版本已激活", releases.activate(promptId, version));
  }

  @PostMapping("/releases/{promptId}/{version}/rollback")
  public ApiResponse<PromptRelease> rollback(
      @PathVariable("promptId") String promptId, @PathVariable("version") String version) {
    return ApiResponse.success("Prompt 已回滚到指定版本", releases.rollback(promptId, version));
  }
}
