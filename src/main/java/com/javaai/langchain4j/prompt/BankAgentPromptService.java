/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.prompt;

import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class BankAgentPromptService {

  private static final List<String> SYSTEM_MODULES =
      List.of(
          "system.bank-agent-role",
          "system.domain-boundary",
          "system.evidence-policy",
          "system.metric-evidence-adjudication",
          "system.safety-policy",
          "system.response-policy");

  private final PromptRegistry promptRegistry;

  public BankAgentPromptService(PromptRegistry promptRegistry) {
    this.promptRegistry = promptRegistry;
  }

  public String systemPrompt() {
    return promptRegistry
        .compose(SYSTEM_MODULES)
        .replace("{{current_date}}", LocalDate.now().toString());
  }

  public String finalAnswerPrompt(
      String requestMetadata,
      String executionPlan,
      String observations,
      String conversationContext,
      String userPreferences) {
    return promptRegistry
        .get("system.final-answer-context")
        .replace("{{base_system_prompt}}", systemPrompt())
        .replace("{{request_metadata}}", safe(requestMetadata))
        .replace("{{execution_plan}}", safe(executionPlan))
        .replace("{{execution_observations}}", safe(observations))
        .replace("{{conversation_context}}", safe(conversationContext))
        .replace("{{user_preferences}}", safe(userPreferences));
  }

  public String generalChatPrompt(String currentDate, String context) {
    return promptRegistry
        .get("system.general-chat")
        .replace("{{current_date}}", safe(currentDate))
        .replace("{{conversation_context}}", safe(context));
  }

  private String safe(String value) {
    return value == null ? "" : value;
  }

  public List<PromptDescriptor> activeModules() {
    return SYSTEM_MODULES.stream().map(promptRegistry::descriptor).toList();
  }
}
