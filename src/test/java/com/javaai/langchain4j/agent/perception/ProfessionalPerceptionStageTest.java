package com.javaai.langchain4j.agent.perception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.assistant.PerceptionAssistant;
import com.javaai.langchain4j.knowledge.metric.MetricDictionary;
import com.javaai.langchain4j.prompt.PromptRegistry;
import org.junit.jupiter.api.Test;

class ProfessionalPerceptionStageTest {

  @Test
  void bankAnnualReportWordingDoesNotBypassSemanticIntentAnalysis() {
    PerceptionAssistant assistant = mock(PerceptionAssistant.class);
    PromptRegistry prompts = mock(PromptRegistry.class);
    when(prompts.get("perception.intent-classifier")).thenReturn("intent-classifier");
    when(assistant.analyze(anyString(), anyString()))
        .thenReturn(
            """
            {"domain":"BANK_ANNUAL_REPORT","intent":"BUSINESS_ANALYSIS",
             "banks":["招商银行"],"years":[2024],"metrics":["净息差"],
             "outputFormat":"DEFAULT","riskLevel":"NORMAL","missingFields":[],
             "confidence":0.96,"reason":"分析净息差下降原因",
             "comparisonTargets":[],"analysisDimensions":["变化原因"],"ambiguities":[],
             "slotResolutions":{
               "banks":{"operation":"SET","source":"CURRENT_MESSAGE","evidence":"招商银行"},
               "years":{"operation":"SET","source":"CURRENT_MESSAGE","evidence":"2024年"},
               "metrics":{"operation":"SET","source":"CURRENT_MESSAGE","evidence":"净息差"},
               "intent":{"operation":"SET","source":"MODEL_INFERENCE","evidence":"分析下降原因"}
             }}
            """);
    ObjectMapper json = new ObjectMapper();
    ProfessionalPerceptionStage stage =
        new ProfessionalPerceptionStage(assistant, prompts, json, new MetricDictionary(json));

    ResolvedConversationGoal goal =
        stage.analyzeGoal("分析招商银行2024年年报中净息差下降的原因", "", "[]");

    assertEquals(IntentType.BUSINESS_ANALYSIS, goal.intent());
    assertEquals(java.util.List.of("变化原因"), goal.analysisDimensions());
    assertEquals(SlotSource.CURRENT_MESSAGE, goal.slotResolutions().get("banks").source());
    verify(assistant).analyze(anyString(), anyString());
  }

  @Test
  void capturesSlotReplacementAndInheritanceAsOneResolvedGoal() {
    PerceptionAssistant assistant = mock(PerceptionAssistant.class);
    PromptRegistry prompts = mock(PromptRegistry.class);
    when(prompts.get("perception.intent-classifier")).thenReturn("intent-classifier");
    when(assistant.analyze(anyString(), anyString()))
        .thenReturn(
            """
            {"domain":"BANK_ANNUAL_REPORT","intent":"TREND_ANALYSIS",
             "banks":["工商银行"],"years":[2022,2023,2024],"metrics":["净息差"],
             "outputFormat":"DEFAULT","riskLevel":"NORMAL","missingFields":[],
             "confidence":0.94,"reason":"替换银行并继承时间和指标",
             "comparisonTargets":[],"analysisDimensions":["趋势"],"ambiguities":[],
             "slotResolutions":{
               "banks":{"operation":"REPLACE","source":"CURRENT_MESSAGE","evidence":"那工商银行呢"},
               "years":{"operation":"INHERIT","source":"RECENT_TURN","evidence":"继承2022至2024年"},
               "metrics":{"operation":"INHERIT","source":"RECENT_TURN","evidence":"继承净息差"},
               "intent":{"operation":"INHERIT","source":"RECENT_TURN","evidence":"延续趋势分析"}
             }}
            """);
    ObjectMapper json = new ObjectMapper();
    ProfessionalPerceptionStage stage =
        new ProfessionalPerceptionStage(assistant, prompts, json, new MetricDictionary(json));

    ResolvedConversationGoal goal =
        stage.analyzeGoal(
            "那工商银行呢？",
            "上一轮分析招商银行2022至2024年净息差趋势",
            "[{\"type\":\"USER\",\"text\":\"分析招商银行净息差趋势\"}]");

    assertEquals(java.util.List.of("工商银行"), goal.banks());
    assertEquals(java.util.List.of(2022, 2023, 2024), goal.years());
    assertEquals(java.util.List.of("净息差"), goal.metrics());
    assertEquals(SlotOperation.REPLACE, goal.slotResolutions().get("banks").operation());
    assertEquals(SlotOperation.INHERIT, goal.slotResolutions().get("years").operation());
    assertTrue(goal.ambiguities().isEmpty());
  }

  @Test
  void replacesPriorBankWhenFollowUpRepeatsTheSameLookupForAnotherBank() {
    PerceptionAssistant assistant = mock(PerceptionAssistant.class);
    PromptRegistry prompts = mock(PromptRegistry.class);
    when(prompts.get("perception.intent-classifier")).thenReturn("intent-classifier");
    when(assistant.analyze(anyString(), anyString()))
        .thenReturn(
            """
            {"domain":"BANK_ANNUAL_REPORT","intent":"METRIC_COMPARISON",
             "banks":["平安银行","上海银行"],"years":[2024],"metrics":["管理费用"],
             "outputFormat":"DEFAULT","riskLevel":"NORMAL","missingFields":[],
             "confidence":0.95,"reason":"对另一家银行执行相同查询",
             "comparisonTargets":["平安银行","上海银行"],"analysisDimensions":[],"ambiguities":[],
             "slotResolutions":{
               "banks":{"operation":"REPLACE","source":"CURRENT_MESSAGE","evidence":"平安银行"},
               "years":{"operation":"INHERIT","source":"RECENT_TURN","evidence":"2024年"},
               "metrics":{"operation":"INHERIT","source":"RECENT_TURN","evidence":"管理费用"},
               "intent":{"operation":"INHERIT","source":"RECENT_TURN","evidence":"查询同一指标"}
             }}
            """);
    ObjectMapper json = new ObjectMapper();
    ProfessionalPerceptionStage stage =
        new ProfessionalPerceptionStage(assistant, prompts, json, new MetricDictionary(json));

    ResolvedConversationGoal goal =
        stage.analyzeGoal(
            "平安银行的也查下",
            "上一轮查询上海银行2024年管理费用",
            "[{\"type\":\"USER\",\"text\":\"查下上海银行24年管理费用\"}]");

    assertEquals(java.util.List.of("平安银行"), goal.banks());
    assertEquals(java.util.List.of(2024), goal.years());
    assertEquals(java.util.List.of("管理费用"), goal.metrics());
    assertEquals(IntentType.METRIC_QUERY, goal.intent());
    assertTrue(goal.comparisonTargets().isEmpty());
  }
}
