/** 文件职责：封装外部能力调用、资源管理或请求分发。 */
package com.javaai.langchain4j.memory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ContextBudgetManager {
  private final int maxTokens;
  private final double compressionThreshold;

  public ContextBudgetManager(
      @Value("${memory.context.model-max-tokens:${memory.context.max-tokens:1000000}}")
          int maxTokens,
      @Value("${memory.context.compression-threshold:0.8}") double threshold) {
    this.maxTokens = Math.max(1000, maxTokens);
    this.compressionThreshold = Math.max(0.5, Math.min(threshold, 0.95));
  }

  public int estimateTokens(String text) {
    if (text == null || text.isBlank()) return 0;
    int ascii = 0;
    for (int i = 0; i < text.length(); i++) if (text.charAt(i) < 128) ascii++;
    return (int) Math.ceil((text.length() - ascii) * 0.7 + ascii / 4.0);
  }

  public boolean shouldCompress(String text) {
    return estimateTokens(text) >= maxTokens * compressionThreshold;
  }

  public int maxTokens() {
    return maxTokens;
  }
}
