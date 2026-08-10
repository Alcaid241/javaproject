/** 文件职责：声明或实现 LangChain4j 模型调用边界及结构化交互契约。 */
package com.javaai.langchain4j.agent.perception;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import dev.langchain4j.service.spring.AiService;
import dev.langchain4j.service.spring.AiServiceWiringMode;

@AiService(wiringMode = AiServiceWiringMode.EXPLICIT, chatModel = "qwenChatModel")
public interface PerceptionAssistant {

  @SystemMessage("{{perception_prompt}}")
  String analyze(@V("perception_prompt") String perceptionPrompt, @UserMessage String userMessage);
}
