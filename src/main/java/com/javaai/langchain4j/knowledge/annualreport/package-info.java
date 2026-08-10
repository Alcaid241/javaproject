/**
 * 可替换的银行年报提取插槽。
 *
 * <p>替换当前实现时，实现 {@link
 * com.javaai.langchain4j.knowledge.annualreport.AnnualReportExtractionProvider}，将实现注册为 Spring
 * Bean，并把 {@code annual-report.extraction.provider} 配置为该实现返回的 ID。平台只选择一个
 * Provider；Provider 返回候选结果，候选审计、向量化和 Neo4j 写入仍由平台统一完成。
 */
package com.javaai.langchain4j.knowledge.annualreport;
