/** 文件职责：从高置信度向量片段中抽取本次查询指定的指标数值。 */
package com.javaai.langchain4j.knowledge.assistant;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import dev.langchain4j.service.spring.AiServiceWiringMode;

@AiService(wiringMode = AiServiceWiringMode.EXPLICIT, chatModel = "qwenChatModel")
public interface MetricValueRecallExtractor {
  @SystemMessage(
      """
      你是银行年报指标抽取器。只能依据输入的召回片段抽取目标指标，不得补充常识或猜测。
      返回严格 JSON 数组。每项只能包含 vectorId、bankName、reportYear、metricCode、metricName、
      rawValue、numericValue、unit、scope、evidence、uncertain、uncertaintyReason。
      numericValue 必须是纯数字；evidence 必须是片段中的原文证据。
      校验状态为 CONFLICT 的片段也允许抽取，但 uncertain 必须为 true，并依据片段内容说明
      数值、单位、统计口径、年份或文本解析中的具体不确定点；不得把 CONFLICT 候选表述为确定事实。
      找不到目标指标的数值及单位时返回 []。
      """)
  String extract(@UserMessage String input);
}
