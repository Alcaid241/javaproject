/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.conversation.controller;

import com.javaai.langchain4j.memory.store.MongoChatMemoryStore;
import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.conversation.dto.ConversationMessageResponse;
import com.javaai.langchain4j.conversation.dto.ConversationResponse;
import com.javaai.langchain4j.conversation.service.ConversationMessageMapper;
import com.javaai.langchain4j.conversation.service.ConversationService;
import com.javaai.langchain4j.memory.ConversationContextService;
import com.javaai.langchain4j.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/conversations")
@Tag(name = "会话管理", description = "创建、查询、置顶和删除当前用户的聊天会话")
public class ConversationController {

  private final ConversationService conversationService;
  private final MongoChatMemoryStore chatMemoryStore;
  private final ConversationMessageMapper messageMapper;
  private final ConversationContextService contextService;

  public ConversationController(
      ConversationService conversationService,
      MongoChatMemoryStore chatMemoryStore,
      ConversationMessageMapper messageMapper,
      ConversationContextService contextService) {
    this.conversationService = conversationService;
    this.chatMemoryStore = chatMemoryStore;
    this.messageMapper = messageMapper;
    this.contextService = contextService;
  }

  /** 为当前用户创建一个新的聊天会话。 */
  @Operation(summary = "创建聊天会话")
  @PostMapping
  public ApiResponse<ConversationResponse> create(@AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "创建成功", ConversationResponse.from(conversationService.create(user.getId())));
  }

  /** 查询当前用户的全部聊天会话。 */
  @Operation(summary = "查询聊天会话列表")
  @GetMapping
  public ApiResponse<List<ConversationResponse>> list(@AuthenticationPrincipal User user) {
    List<ConversationResponse> conversations =
        conversationService.listByUserId(user.getId()).stream()
            .map(ConversationResponse::from)
            .toList();
    return ApiResponse.success("获取成功", conversations);
  }

  /** 查询指定会话中的历史消息，并校验会话归属。 */
  @Operation(summary = "查询会话消息")
  @GetMapping("/{conversationId}/messages")
  public ApiResponse<List<ConversationMessageResponse>> messages(
      @PathVariable("conversationId") Long conversationId, @AuthenticationPrincipal User user) {
    conversationService.requireOwnedConversation(conversationId, user.getId());
    List<ConversationMessageResponse> messages =
        chatMemoryStore.getMessages(conversationId).stream()
            .map(messageMapper::toDisplayMessage)
            .filter(java.util.Objects::nonNull)
            .toList();
    return ApiResponse.success("获取成功", messages);
  }

  /** 设置或取消指定会话的置顶状态。 */
  @Operation(summary = "设置会话置顶状态")
  @PutMapping("/{conversationId}/pin")
  public ApiResponse<ConversationResponse> pin(
      @PathVariable("conversationId") Long conversationId,
      @RequestParam("pinned") boolean pinned,
      @AuthenticationPrincipal User user) {
    return ApiResponse.success(
        pinned ? "置顶成功" : "已取消置顶",
        ConversationResponse.from(
            conversationService.setPinned(conversationId, user.getId(), pinned)));
  }

  /** 删除指定会话，并清理该会话的上下文记忆。 */
  @Operation(summary = "删除聊天会话")
  @DeleteMapping("/{conversationId}")
  public ApiResponse<Void> delete(
      @PathVariable("conversationId") Long conversationId, @AuthenticationPrincipal User user) {
    conversationService.requireOwnedConversation(conversationId, user.getId());
    contextService.clear(conversationId, user.getId());
    conversationService.delete(conversationId, user.getId());
    return ApiResponse.success("删除成功", null);
  }
}
