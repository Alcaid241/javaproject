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

  @PostMapping
  public ApiResponse<ConversationResponse> create(@AuthenticationPrincipal User user) {
    return ApiResponse.success(
        "创建成功", ConversationResponse.from(conversationService.create(user.getId())));
  }

  @GetMapping
  public ApiResponse<List<ConversationResponse>> list(@AuthenticationPrincipal User user) {
    List<ConversationResponse> conversations =
        conversationService.listByUserId(user.getId()).stream()
            .map(ConversationResponse::from)
            .toList();
    return ApiResponse.success("获取成功", conversations);
  }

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

  @DeleteMapping("/{conversationId}")
  public ApiResponse<Void> delete(
      @PathVariable("conversationId") Long conversationId, @AuthenticationPrincipal User user) {
    conversationService.requireOwnedConversation(conversationId, user.getId());
    contextService.clear(conversationId, user.getId());
    conversationService.delete(conversationId, user.getId());
    return ApiResponse.success("删除成功", null);
  }
}
