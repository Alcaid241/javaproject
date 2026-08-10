/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.conversation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.javaai.langchain4j.conversation.entity.ChatConversation;
import com.javaai.langchain4j.conversation.mapper.ChatConversationMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class ConversationService {

  private final ChatConversationMapper conversationMapper;

  public ConversationService(ChatConversationMapper conversationMapper) {
    this.conversationMapper = conversationMapper;
  }

  public ChatConversation create(Long userId) {
    LocalDateTime now = LocalDateTime.now();
    ChatConversation conversation = new ChatConversation();
    conversation.setUserId(userId);
    conversation.setTitle("新对话");
    conversation.setPinned(false);
    conversation.setCreatedAt(now);
    conversation.setUpdatedAt(now);
    conversationMapper.insert(conversation);
    return conversation;
  }

  public List<ChatConversation> listByUserId(Long userId) {
    LambdaQueryWrapper<ChatConversation> query = new LambdaQueryWrapper<>();
    query
        .eq(ChatConversation::getUserId, userId)
        .orderByDesc(ChatConversation::getPinned)
        .orderByDesc(ChatConversation::getUpdatedAt);
    return conversationMapper.selectList(query);
  }

  public ChatConversation requireOwnedConversation(Long conversationId, Long userId) {
    if (conversationId == null) {
      throw new IllegalArgumentException("memoryId 不能为空");
    }
    ChatConversation conversation = conversationMapper.selectById(conversationId);
    if (conversation == null) {
      throw new IllegalArgumentException("会话不存在");
    }
    if (!conversation.getUserId().equals(userId)) {
      throw new AccessDeniedException("无权访问该会话");
    }
    return conversation;
  }

  public Long getRequiredUserId(Long conversationId) {
    ChatConversation conversation = conversationMapper.selectById(conversationId);
    if (conversation == null) {
      throw new IllegalArgumentException("会话不存在");
    }
    return conversation.getUserId();
  }

  public ChatConversation setPinned(Long conversationId, Long userId, boolean pinned) {
    ChatConversation conversation = requireOwnedConversation(conversationId, userId);
    conversation.setPinned(pinned);
    conversationMapper.updateById(conversation);
    return conversation;
  }

  public void delete(Long conversationId, Long userId) {
    requireOwnedConversation(conversationId, userId);
    conversationMapper.deleteById(conversationId);
  }
}
