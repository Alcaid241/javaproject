package com.javaai.langchain4j.memory;

/** 感知层唯一允许读取的会话上下文：历史摘要与最近原始消息窗口。 */
public record SemanticConversationContext(String historySummary, String recentTurnsJson) {}
