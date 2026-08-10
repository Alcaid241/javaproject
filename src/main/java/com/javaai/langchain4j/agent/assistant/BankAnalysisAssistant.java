/** 文件职责：声明或实现 LangChain4j 模型调用边界及结构化交互契约。 */
package com.javaai.langchain4j.agent.assistant;

import dev.langchain4j.service.*;
import dev.langchain4j.service.spring.*;
import reactor.core.publisher.Flux;

@AiService(
    wiringMode = AiServiceWiringMode.EXPLICIT,
    streamingChatModel = "qwenStreamingChatModel",
    chatMemoryProvider = "bankChatMemoryProvider")
public interface BankAnalysisAssistant {
  @SystemMessage("{{resolved_prompt}}")
  Flux<String> chat(
      @MemoryId Long memoryId,
      @V("resolved_prompt") String resolvedPrompt,
      @UserMessage String userMessage);
}
