/** 文件职责：定义该文件所属领域的核心模型、接口或辅助逻辑。 */
package com.javaai.langchain4j.prompt;

import java.time.LocalDateTime;

public record PromptRelease(
    String promptId,
    String version,
    String content,
    String status,
    String changeNote,
    Long createdBy,
    LocalDateTime createdAt,
    LocalDateTime activatedAt) {}
