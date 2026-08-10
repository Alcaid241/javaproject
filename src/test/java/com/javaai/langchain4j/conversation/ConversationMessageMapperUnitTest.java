package com.javaai.langchain4j.conversation;

import com.javaai.langchain4j.conversation.dto.ConversationMessageResponse;
import com.javaai.langchain4j.conversation.service.ConversationMessageMapper;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ConversationMessageMapperUnitTest {

    private final ConversationMessageMapper mapper = new ConversationMessageMapper();

    @Test
    void userHistoryOnlyContainsOriginalQuestion() {
        UserMessage storedMessage = UserMessage.from("""
                小志 231000333333333333 心内科 明天上午 为我选择医生

                //Answer using the following information:
                戴毅主治医师主要从事遗传性神经系统疾病及神经肌肉病方向研究。
                """);

        ConversationMessageResponse response = mapper.toDisplayMessage(storedMessage);

        assertEquals("user", response.role());
        assertEquals("小志 231000333333333333 心内科 明天上午 为我选择医生", response.content());
    }

    @Test
    void aiTextIsDisplayedWithoutModification() {
        ConversationMessageResponse response =
                mapper.toDisplayMessage(AiMessage.from("已为你选择合适的心内科医生。"));

        assertEquals("assistant", response.role());
        assertEquals("已为你选择合适的心内科医生。", response.content());
    }

    @Test
    void systemMessagesAreNotDisplayed() {
        assertNull(mapper.toDisplayMessage(SystemMessage.from("内部系统提示词")));
    }
}
