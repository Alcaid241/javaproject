/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.conversation.service;

import com.javaai.langchain4j.conversation.dto.ConversationMessageResponse;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import org.springframework.stereotype.Component;

@Component
public class ConversationMessageMapper {

  private static final String RAG_CONTEXT_MARKER = "Answer using the following information:";

  public ConversationMessageResponse toDisplayMessage(ChatMessage message) {
    if (message instanceof UserMessage userMessage && userMessage.hasSingleText()) {
      String originalQuestion = removeRagContext(userMessage.singleText());
      return originalQuestion.isBlank()
          ? null
          : new ConversationMessageResponse("user", originalQuestion);
    }

    if (message instanceof AiMessage aiMessage
        && aiMessage.text() != null
        && !aiMessage.text().isBlank()) {
      return new ConversationMessageResponse("assistant", aiMessage.text());
    }

    // 系统消息、工具调用请求和工具执行结果只用于模型上下文，不展示在聊天记录中。
    return null;
  }

  String removeRagContext(String text) {
    int markerIndex = text.indexOf(RAG_CONTEXT_MARKER);
    if (markerIndex < 0) {
      return text.trim();
    }

    String question = text.substring(0, markerIndex);
    // LangChain4j 默认模板会在标记前加入 //，一并从展示文本中移除。
    return question.replaceFirst("(?s)\\s*//\\s*$", "").trim();
  }
}
