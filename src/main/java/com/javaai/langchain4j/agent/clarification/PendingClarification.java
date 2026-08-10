package com.javaai.langchain4j.agent.clarification;

import com.javaai.langchain4j.agent.perception.ResolvedConversationGoal;
import java.time.LocalDateTime;

public record PendingClarification(
    Long userId,
    Long conversationId,
    ResolvedConversationGoal partialGoal,
    String question,
    LocalDateTime createdAt) {}
