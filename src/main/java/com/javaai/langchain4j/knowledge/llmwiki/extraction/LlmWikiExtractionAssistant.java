package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import dev.langchain4j.service.spring.AiService;
import dev.langchain4j.service.spring.AiServiceWiringMode;

@AiService(wiringMode = AiServiceWiringMode.EXPLICIT, chatModel = "qwenChatModel")
public interface LlmWikiExtractionAssistant {
  @SystemMessage("{{instructions}}")
  String extract(@V("instructions") String instructions, @UserMessage String documentPages);
}
