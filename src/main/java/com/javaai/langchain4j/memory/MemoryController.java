/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.conversation.service.ConversationService;
import com.javaai.langchain4j.memory.dto.PreferenceUpdateRequest;
import com.javaai.langchain4j.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/memory")
@Tag(name = "对话记忆", description = "管理会话上下文、用户偏好和用户画像候选项")
public class MemoryController {
  private final ConversationContextService contexts;
  private final ConversationService conversations;
  private final UserPreferenceService preferences;
  private final UserProfileInferenceService profileInference;

  public MemoryController(
      ConversationContextService contexts,
      ConversationService conversations,
      UserPreferenceService preferences,
      UserProfileInferenceService profileInference) {
    this.contexts = contexts;
    this.conversations = conversations;
    this.preferences = preferences;
    this.profileInference = profileInference;
  }

  /** 查询指定会话当前保存的语义上下文摘要。 */
  @Operation(summary = "查询会话上下文")
  @GetMapping("/contexts/{conversationId}")
  public ApiResponse<ConversationSummary> context(
      @PathVariable("conversationId") Long conversationId, @AuthenticationPrincipal User user) {
    conversations.requireOwnedConversation(conversationId, user.getId());
    return ApiResponse.success("获取成功", contexts.find(conversationId, user.getId()).orElse(null));
  }

  /** 清除指定会话保存的任务上下文和摘要信息。 */
  @Operation(summary = "清除会话上下文")
  @DeleteMapping("/contexts/{conversationId}")
  public ApiResponse<Void> clear(
      @PathVariable("conversationId") Long conversationId, @AuthenticationPrincipal User user) {
    conversations.requireOwnedConversation(conversationId, user.getId());
    contexts.clear(conversationId, user.getId());
    return ApiResponse.success("当前任务上下文已清空", null);
  }

  /** 查询当前用户已保存的长期分析偏好。 */
  @Operation(summary = "查询用户分析偏好")
  @GetMapping("/preferences")
  public ApiResponse<UserAnalysisPreference> preference(@AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", preferences.find(user.getId()).orElse(null));
  }

  /** 使用请求内容更新当前用户的长期分析偏好。 */
  @Operation(summary = "更新用户分析偏好")
  @PutMapping("/preferences")
  public ApiResponse<UserAnalysisPreference> update(
      @RequestBody PreferenceUpdateRequest request, @AuthenticationPrincipal User user) {
    return ApiResponse.success("偏好已更新", preferences.update(user.getId(), request));
  }

  /** 启用或停用当前用户的个性化分析功能。 */
  @Operation(summary = "设置个性化分析状态")
  @PutMapping("/preferences/personalization")
  public ApiResponse<UserAnalysisPreference> personalization(
      @RequestParam("enabled") boolean enabled, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        enabled ? "个性化已启用" : "个性化已禁用", preferences.setEnabled(user.getId(), enabled));
  }

  /** 删除当前用户保存的全部长期分析偏好。 */
  @Operation(summary = "删除用户分析偏好")
  @DeleteMapping("/preferences")
  public ApiResponse<Void> delete(@AuthenticationPrincipal User user) {
    preferences.delete(user.getId());
    return ApiResponse.success("长期偏好已删除", null);
  }

  /** 查询系统从历史对话中推断出的待确认用户画像候选项。 */
  @Operation(summary = "查询用户画像候选项")
  @GetMapping("/profile-candidates")
  public ApiResponse<java.util.List<UserProfileCandidate>> candidates(
      @AuthenticationPrincipal User user) {
    return ApiResponse.success("获取画像候选成功", profileInference.list(user.getId()));
  }

  /** 确认指定画像候选项，并将其纳入当前用户画像。 */
  @Operation(summary = "确认用户画像候选项")
  @PostMapping("/profile-candidates/{id}/confirm")
  public ApiResponse<UserProfileCandidate> confirm(
      @PathVariable("id") long id, @AuthenticationPrincipal User user) {
    return ApiResponse.success("画像候选已确认", profileInference.confirm(id, user.getId()));
  }

  /** 拒绝指定画像候选项，避免其进入当前用户画像。 */
  @Operation(summary = "拒绝用户画像候选项")
  @PostMapping("/profile-candidates/{id}/reject")
  public ApiResponse<UserProfileCandidate> reject(
      @PathVariable("id") long id, @AuthenticationPrincipal User user) {
    return ApiResponse.success("画像候选已拒绝", profileInference.reject(id, user.getId()));
  }
}
