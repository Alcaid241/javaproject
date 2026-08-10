/** 文件职责：集中声明对应模块的 Spring Bean 和运行参数。 */
package com.javaai.langchain4j.agent.skill.builtin;

import com.javaai.langchain4j.agent.planning.TaskType;
import com.javaai.langchain4j.agent.skill.AgentSkill;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BuiltInSkillConfig {
  @Bean
  AgentSkill metricExtractSkill() {
    return skill("finance.metric.extract", TaskType.METRIC_EXTRACT, "提取指标候选值与来源");
  }

  @Bean
  AgentSkill metricValidateSkill() {
    return skill("finance.metric.validate", TaskType.METRIC_VALIDATE, "校验指标口径、单位、年份和证据充分性");
  }

  @Bean
  AgentSkill metricCalculateSkill() {
    return skill("finance.metric.calculate", TaskType.METRIC_CALCULATE, "依据标准指标公式组织计算输入");
  }

  @Bean
  AgentSkill bankCompareSkill() {
    return skill("finance.bank.compare", TaskType.BANK_COMPARE, "组织同口径银行或年份对比");
  }

  @Bean
  AgentSkill riskSummarizeSkill() {
    return skill("finance.risk.summarize", TaskType.RISK_SUMMARIZE, "汇总风险证据和限制条件");
  }

  @Bean
  AgentSkill documentSummarizeSkill() {
    return skill("knowledge.document.summarize", TaskType.DOCUMENT_SUMMARIZE, "整理文档主题、实体和关键证据");
  }

  @Bean
  AgentSkill answerGenerateSkill() {
    return skill("response.generate", TaskType.ANSWER_GENERATE, "汇总已执行步骤供最终回答模型使用");
  }

  private AgentSkill skill(String id, TaskType type, String description) {
    return new ObservationProcessingSkill(id, type, description);
  }
}
