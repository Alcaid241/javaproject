package com.javaai.langchain4j.conversation;

import com.javaai.langchain4j.conversation.entity.ChatConversation;
import com.javaai.langchain4j.conversation.mapper.ChatConversationMapper;
import com.javaai.langchain4j.conversation.service.ConversationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConversationAuthorizationUnitTest {

    private ChatConversationMapper conversationMapper;
    private ConversationService conversationService;

    @BeforeEach
    void setUp() {
        conversationMapper = mock(ChatConversationMapper.class);
        conversationService = new ConversationService(conversationMapper);
    }

    @Test
    void ownerCanAccessConversation() {
        ChatConversation conversation = conversation(100L, 1L);
        when(conversationMapper.selectById(100L)).thenReturn(conversation);

        ChatConversation result = conversationService.requireOwnedConversation(100L, 1L);

        assertEquals(100L, result.getId());
        assertEquals(1L, result.getUserId());
    }

    @Test
    void anotherUserCannotAccessConversation() {
        when(conversationMapper.selectById(100L)).thenReturn(conversation(100L, 1L));

        assertThrows(
                AccessDeniedException.class,
                () -> conversationService.requireOwnedConversation(100L, 2L)
        );
    }

    @Test
    void missingConversationIsRejected() {
        when(conversationMapper.selectById(999L)).thenReturn(null);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> conversationService.requireOwnedConversation(999L, 1L)
        );

        assertEquals("会话不存在", exception.getMessage());
    }

    private ChatConversation conversation(Long id, Long userId) {
        ChatConversation conversation = new ChatConversation();
        conversation.setId(id);
        conversation.setUserId(userId);
        conversation.setTitle("测试会话");
        return conversation;
    }
}
