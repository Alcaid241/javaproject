/** 文件职责：定义跨组件传递的结构化数据及其字段语义。 */
package com.javaai.langchain4j.memory;

import com.javaai.langchain4j.contract.VersionedContract;

public record MemoryHit(int messageIndex, String role, String content, double score)
    implements VersionedContract {}
