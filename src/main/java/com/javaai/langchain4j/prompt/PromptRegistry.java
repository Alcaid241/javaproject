/** 文件职责：维护对应能力的注册、发现和元数据目录。 */
package com.javaai.langchain4j.prompt;

import java.util.List;

public interface PromptRegistry {
  String get(String promptId);

  String get(String promptId, String version);

  String compose(List<String> promptIds);

  PromptDescriptor descriptor(String promptId);

  List<PromptDescriptor> descriptors();

  List<PromptUsage> usage();
}
