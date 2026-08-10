/** 文件职责：负责对应领域数据的持久化、查询或存储适配。 */
package com.javaai.langchain4j.memory;

import java.util.Optional;

public interface WorkingContextStore {
  Optional<WorkingContext> find(Long conversationId, Long userId);

  void save(WorkingContext context);

  void delete(Long conversationId, Long userId);
}
