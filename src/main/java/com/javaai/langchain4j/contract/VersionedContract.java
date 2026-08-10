/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.contract;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Marker for payloads persisted or exchanged across Agent boundaries. */
public interface VersionedContract {

  String CONTRACT_VERSION = "1.0";

  @JsonProperty(access = JsonProperty.Access.READ_ONLY)
  default String contractVersion() {
    return CONTRACT_VERSION;
  }
}
