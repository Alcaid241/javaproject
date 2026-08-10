/** 文件职责：执行对应流程的规则校验、保护或决策判断。 */
package com.javaai.langchain4j.agent.reflection;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ReflectionEvaluator {
  public List<ReflectionRecommendation> evaluate(ReflectionMetrics metrics) {
    List<ReflectionRecommendation> result = new ArrayList<>();
    if (metrics.executions() < 10) {
      result.add(
          new ReflectionRecommendation(
              "INSUFFICIENT_SAMPLE",
              "LOW",
              "evaluation",
              "当前有效任务样本少于 10 条",
              "继续收集真实任务，暂不变更生产 Prompt"));
    }
    if (metrics.retrievalHitRate() < 0.65) {
      result.add(
          new ReflectionRecommendation(
              "LOW_RETRIEVAL_HIT",
              "HIGH",
              "execution.query-rewriter",
              "知识检索命中率低于 65%",
              "生成 Query 改写规则候选，增加指标别名和三大分析主题词"));
    }
    if (metrics.executionFailureRate() > 0.15) {
      result.add(
          new ReflectionRecommendation(
              "HIGH_EXECUTION_FAILURE",
              "HIGH",
              "planning.task-planner",
              "Agent 任务失败率高于 15%",
              "按失败类型抽样复盘，生成规划 Prompt 候选版本"));
    }
    if (metrics.skillRetryRate() > 0.20) {
      result.add(
          new ReflectionRecommendation(
              "HIGH_SKILL_RETRY",
              "MEDIUM",
              "agent.resilience",
              "Skill 重试率高于 20%",
              "按 LLM、JSON、Neo4j 和空检索分类调整超时与重试策略"));
    }
    if (metrics.rejectedClaims() > 0) {
      result.add(
          new ReflectionRecommendation(
              "UNSUPPORTED_CLAIMS",
              "HIGH",
              "system.evidence-policy",
              "回答中存在被证据校验拒绝的断言",
              "收紧量化结论的 Evidence 要求，但不固定整体输出格式"));
    }
    if (metrics.averageSkillDurationMs() > 15_000) {
      result.add(
          new ReflectionRecommendation(
              "SLOW_SKILLS",
              "MEDIUM",
              "agent.skill",
              "Skill 平均耗时超过 15 秒",
              "核对慢 Skill 的模型调用、检索数量和超时配置"));
    }
    return List.copyOf(result);
  }
}
