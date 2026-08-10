/** 文件职责：表示带真实相似度及来源信息的向量召回结果。 */
package com.javaai.langchain4j.knowledge.model;

public record VectorRecallMatch(
    String id, String text, String source, String documentName, double score) {}
