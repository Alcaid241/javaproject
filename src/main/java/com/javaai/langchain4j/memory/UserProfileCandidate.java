/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.contract.VersionedContract;
import java.time.LocalDateTime;

public record UserProfileCandidate(
    long id,
    Long userId,
    String category,
    String value,
    int evidenceCount,
    double confidence,
    String status,
    LocalDateTime firstSeenAt,
    LocalDateTime updatedAt,
    LocalDateTime confirmedAt)
    implements VersionedContract {}
