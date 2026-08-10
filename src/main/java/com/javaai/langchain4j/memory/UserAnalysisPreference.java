/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.memory;

import java.time.LocalDateTime;
import java.util.List;

public record UserAnalysisPreference(
    Long userId,
    List<String> preferredBanks,
    List<String> preferredMetrics,
    String preferredOutputFormat,
    String analysisDepth,
    boolean personalizationEnabled,
    LocalDateTime updatedAt) {
  public UserAnalysisPreference {
    preferredBanks = preferredBanks == null ? List.of() : List.copyOf(preferredBanks);
    preferredMetrics = preferredMetrics == null ? List.of() : List.copyOf(preferredMetrics);
  }
}
