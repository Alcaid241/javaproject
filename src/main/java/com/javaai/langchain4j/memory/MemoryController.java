/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.conversation.service.ConversationService;
import com.javaai.langchain4j.memory.dto.PreferenceUpdateRequest;
import com.javaai.langchain4j.user.entity.User;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/memory")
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

  @GetMapping("/contexts/{conversationId}")
  public ApiResponse<ConversationSummary> context(
      @PathVariable("conversationId") Long conversationId, @AuthenticationPrincipal User user) {
    conversations.requireOwnedConversation(conversationId, user.getId());
    return ApiResponse.success("获取成功", contexts.find(conversationId, user.getId()).orElse(null));
  }

  @DeleteMapping("/contexts/{conversationId}")
  public ApiResponse<Void> clear(
      @PathVariable("conversationId") Long conversationId, @AuthenticationPrincipal User user) {
    conversations.requireOwnedConversation(conversationId, user.getId());
    contexts.clear(conversationId, user.getId());
    return ApiResponse.success("当前任务上下文已清空", null);
  }

  @GetMapping("/preferences")
  public ApiResponse<UserAnalysisPreference> preference(@AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", preferences.find(user.getId()).orElse(null));
  }

  @PutMapping("/preferences")
  public ApiResponse<UserAnalysisPreference> update(
      @RequestBody PreferenceUpdateRequest request, @AuthenticationPrincipal User user) {
    return ApiResponse.success("偏好已更新", preferences.update(user.getId(), request));
  }

  @PutMapping("/preferences/personalization")
  public ApiResponse<UserAnalysisPreference> personalization(
      @RequestParam("enabled") boolean enabled, @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        enabled ? "个性化已启用" : "个性化已禁用", preferences.setEnabled(user.getId(), enabled));
  }

  @DeleteMapping("/preferences")
  public ApiResponse<Void> delete(@AuthenticationPrincipal User user) {
    preferences.delete(user.getId());
    return ApiResponse.success("长期偏好已删除", null);
  }

  @GetMapping("/profile-candidates")
  public ApiResponse<java.util.List<UserProfileCandidate>> candidates(
      @AuthenticationPrincipal User user) {
    return ApiResponse.success("获取画像候选成功", profileInference.list(user.getId()));
  }

  @PostMapping("/profile-candidates/{id}/confirm")
  public ApiResponse<UserProfileCandidate> confirm(
      @PathVariable("id") long id, @AuthenticationPrincipal User user) {
    return ApiResponse.success("画像候选已确认", profileInference.confirm(id, user.getId()));
  }

  @PostMapping("/profile-candidates/{id}/reject")
  public ApiResponse<UserProfileCandidate> reject(
      @PathVariable("id") long id, @AuthenticationPrincipal User user) {
    return ApiResponse.success("画像候选已拒绝", profileInference.reject(id, user.getId()));
  }
}
