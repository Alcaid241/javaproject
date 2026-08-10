/** 文件职责：声明或实现 LangChain4j 模型调用边界及结构化交互契约。 */
package com.javaai.langchain4j.agent.assistant;

import dev.langchain4j.service.*;
import dev.langchain4j.service.spring.*;

@AiService(wiringMode = AiServiceWiringMode.EXPLICIT, chatModel = "qwenChatModel")
public interface ContextCompressionAssistant {
  @SystemMessage("{{resolved_prompt}}")
  String compress(@V("resolved_prompt") String resolvedPrompt, @UserMessage String history);

  default String compress(String history) {
    return compress("", history);
  }
}
