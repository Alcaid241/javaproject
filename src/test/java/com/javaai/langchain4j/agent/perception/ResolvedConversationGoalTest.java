package com.javaai.langchain4j.agent.perception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.assistant.PerceptionAssistant;
import com.javaai.langchain4j.prompt.PromptRegistry;
import org.junit.jupiter.api.Test;

class ResolvedConversationGoalTest {

  @Test
  void perceptionFunnelExposesResolvedGoalForProfessionalRoute() {
    PerceptionAssistant assistant = mock(PerceptionAssistant.class);
    PromptRegistry prompts = mock(PromptRegistry.class);
    when(prompts.get("perception.intent-classifier")).thenReturn("intent");
    when(assistant.analyze(anyString(), anyString()))
        .thenReturn(
            """
            {"domain":"BANK_ANNUAL_REPORT","intent":"METRIC_QUERY",
             "banks":["招商银行"],"years":[2024],"metrics":["净利润"],
             "outputFormat":"DEFAULT","riskLevel":"NORMAL","missingFields":[],
             "confidence":0.97,"reason":"exact metric query",
             "comparisonTargets":[],"analysisDimensions":[],"ambiguities":[],
             "slotResolutions":{}}
            """);
    PerceptionService service =
        new PerceptionService(
            assistant, new PerceptionSafetyGuard(), prompts, new ObjectMapper());

    PerceptionFunnelResult funnel =
        service.analyzeFunnel("查询招商银行2024年净利润", "", "[]");

    assertEquals(RequestRoute.PROFESSIONAL, funnel.route());
    assertNotNull(funnel.goal());
    assertEquals("查询招商银行2024年净利润", funnel.goal().currentRequest());
    assertEquals(java.util.List.of("招商银行"), funnel.goal().banks());
    assertEquals(2, funnel.stages().size());
    assertEquals("SEMANTIC", funnel.stages().get(1).stage());
    verify(assistant).analyze(anyString(), anyString());
  }
}
