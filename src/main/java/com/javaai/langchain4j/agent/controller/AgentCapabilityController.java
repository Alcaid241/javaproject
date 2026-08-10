/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.agent.controller;

import com.javaai.langchain4j.agent.skill.SkillDescriptor;
import com.javaai.langchain4j.agent.skill.SkillManifest;
import com.javaai.langchain4j.agent.skill.SkillRegistry;
import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.contract.ToolDescriptor;
import com.javaai.langchain4j.contract.UnifiedToolCatalog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/agent/capabilities")
@Tag(name = "Agent 能力", description = "查询当前系统已注册的 Skill 与工具能力")
public class AgentCapabilityController {
  private final SkillRegistry skills;
  private final UnifiedToolCatalog tools;

  public AgentCapabilityController(SkillRegistry skills, UnifiedToolCatalog tools) {
    this.skills = skills;
    this.tools = tools;
  }

  /** 查询系统已注册的 Agent 能力描述。 */
  @Operation(summary = "查询 Agent 能力列表")
  @GetMapping
  public ApiResponse<List<SkillDescriptor>> list() {
    return ApiResponse.success("获取能力列表成功", skills.descriptors());
  }

  /** 查询所有可供规划器和执行器使用的 Skill 清单。 */
  @Operation(summary = "查询 Skill 清单")
  @GetMapping("/skills")
  public ApiResponse<List<SkillManifest>> skillManifests() {
    return ApiResponse.success("Skill manifests", skills.manifests());
  }

  /** 查询统一工具目录中可用的底层工具。 */
  @Operation(summary = "查询工具目录")
  @GetMapping("/tools")
  public ApiResponse<List<ToolDescriptor>> toolCatalog() {
    return ApiResponse.success("Unified tool catalog", tools.descriptors());
  }
}
