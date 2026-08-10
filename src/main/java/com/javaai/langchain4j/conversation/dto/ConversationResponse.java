/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.conversation.dto;

import com.javaai.langchain4j.conversation.entity.ChatConversation;
import java.time.LocalDateTime;

public record ConversationResponse(
    Long id, String title, boolean pinned, LocalDateTime createdAt, LocalDateTime updatedAt) {
  public static ConversationResponse from(ChatConversation conversation) {
    return new ConversationResponse(
        conversation.getId(),
        conversation.getTitle(),
        Boolean.TRUE.equals(conversation.getPinned()),
        conversation.getCreatedAt(),
        conversation.getUpdatedAt());
  }
}
