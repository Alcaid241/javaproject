package com.javaai.langchain4j.agent.perception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.agent.assistant.PerceptionAssistant;
import com.javaai.langchain4j.prompt.PromptRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class PerceptionServiceTest {

    @Test
    void routesDateQuestionThroughSingleUnifiedSemanticCall() {
        PerceptionAssistant assistant = mock(PerceptionAssistant.class);
        PromptRegistry registry = mock(PromptRegistry.class);
        when(registry.get("perception.intent-classifier")).thenReturn("classifier");
        when(assistant.analyze(anyString(), anyString())).thenReturn("""
                {"domain":"GENERAL_CHAT","intent":"OTHER","banks":[],"years":[],"metrics":[],
                 "outputFormat":"DEFAULT","riskLevel":"NORMAL","missingFields":[],
                 "confidence":0.99,"reason":"A normal date question"}
                """);
        PerceptionService service = new PerceptionService(
                assistant, new PerceptionSafetyGuard(), registry, new ObjectMapper());

        PerceptionResult result = service.analyze("\u4eca\u5929\u661f\u671f\u51e0");

        assertEquals(DomainType.GENERAL_CHAT, result.domain());
        assertEquals(RequestRoute.GENERAL_CHAT, service.route(result));
        verify(assistant).analyze(anyString(), anyString());
    }

    @Test
    void classifiesFollowUpUsingSummaryAndFullConversationHistory() {
        PerceptionAssistant assistant = mock(PerceptionAssistant.class);
        PromptRegistry registry = mock(PromptRegistry.class);
        when(registry.get("perception.intent-classifier")).thenReturn("classifier");
        when(assistant.analyze(anyString(), anyString()))
                .thenReturn("""
                        {"domain":"GENERAL_CHAT","intent":"OTHER","banks":[],"years":[],"metrics":[],
                         "outputFormat":"DEFAULT","riskLevel":"NORMAL","missingFields":[],
                         "confidence":0.98,"reason":"The user is correcting the preceding date answer"}
                        """);
        PerceptionService service = new PerceptionService(
                assistant, new PerceptionSafetyGuard(), registry, new ObjectMapper());

        PerceptionResult result = service.analyze(
                "\u4e0d\u5bf9",
                "Previous goal: answer today's weekday",
                "[{\"type\":\"USER\",\"text\":\"What weekday is today?\"},"
                        + "{\"type\":\"AI\",\"text\":\"Sunday\"}]");

        assertEquals(RequestRoute.GENERAL_CHAT, service.route(result));
        verify(assistant).analyze(
                anyString(),
                org.mockito.ArgumentMatchers.argThat(value ->
                        value.contains("Previous goal") && value.contains("Sunday")
                                && value.contains("\u4e0d\u5bf9")));
    }

    @Test
    void routesNormalProfessionalAndDangerousRequestsSeparately() {
        PerceptionAssistant assistant = mock(PerceptionAssistant.class);
        PromptRegistry registry = mock(PromptRegistry.class);
        PerceptionService service = new PerceptionService(
                assistant, new PerceptionSafetyGuard(), registry, new ObjectMapper());

        PerceptionResult general = new PerceptionResult(
                true, false, DomainType.GENERAL_CHAT, IntentType.OTHER,
                java.util.List.of(), java.util.List.of(), java.util.List.of(), OutputFormat.DEFAULT,
                RiskLevel.NORMAL, java.util.List.of(), 0.9, "常规聊天", null);
        PerceptionResult professional = new PerceptionResult(
                true, false, DomainType.BANK_ANNUAL_REPORT, IntentType.METRIC_QUERY,
                java.util.List.of(), java.util.List.of(), java.util.List.of(), OutputFormat.DEFAULT,
                RiskLevel.NORMAL, java.util.List.of(), 0.9, "专业问题", null);
        PerceptionResult dangerous = new PerceptionResult(
                false, false, DomainType.OUT_OF_SCOPE, IntentType.OTHER,
                java.util.List.of(), java.util.List.of(), java.util.List.of(), OutputFormat.DEFAULT,
                RiskLevel.HIGH, java.util.List.of(), 1, "危险请求", "拒绝执行");

        assertEquals(RequestRoute.GENERAL_CHAT, service.route(general));
        assertEquals(RequestRoute.PROFESSIONAL, service.route(professional));
        assertEquals(RequestRoute.DANGEROUS, service.route(dangerous));
        verifyNoInteractions(assistant, registry);
    }

    @Test
    void normalizesStructuredBankRequest() {
        PerceptionAssistant assistant = mock(PerceptionAssistant.class);
        PromptRegistry registry = mock(PromptRegistry.class);
        when(registry.get("perception.intent-classifier")).thenReturn("classifier");
        when(assistant.analyze(anyString(), anyString())).thenReturn("""
                {
                  "domain":"BANK_ANNUAL_REPORT",
                  "intent":"METRIC_COMPARISON",
                  "banks":["工商银行","建设银行"],
                  "years":[2024],
                  "metrics":["不良贷款率"],
                  "outputFormat":"TABLE_AND_ANALYSIS",
                  "riskLevel":"NORMAL",
                  "missingFields":[],
                  "confidence":0.96,
                  "reason":"银行指标对比"
                }
                """);
        PerceptionService service = new PerceptionService(
                assistant,
                new PerceptionSafetyGuard(),
                registry,
                new ObjectMapper()
        );

        PerceptionResult result = service.analyze("比较工商银行和建设银行2024年不良贷款率");

        assertTrue(result.accepted());
        assertEquals(IntentType.METRIC_COMPARISON, result.intent());
        assertEquals(2, result.banks().size());
        assertTrue(service.metadata(result).contains("工商银行"));
    }

    @Test
    void explicitBankInFollowUpReplacesHistoricalBankButKeepsInheritedMetricAndYears() {
        PerceptionAssistant assistant = mock(PerceptionAssistant.class);
        PromptRegistry registry = mock(PromptRegistry.class);
        when(registry.get("perception.intent-classifier")).thenReturn("classifier");
        when(assistant.analyze(anyString(), anyString())).thenReturn("""
                {
                  "domain":"BANK_ANNUAL_REPORT",
                  "intent":"TREND_ANALYSIS",
                  "banks":["平安银行"],
                  "years":[2022,2023,2024],
                  "metrics":["拨备覆盖率"],
                  "outputFormat":"DEFAULT",
                  "riskLevel":"NORMAL",
                  "missingFields":[],
                  "confidence":0.95,
                  "reason":"结合上一轮继续分析"
                }
                """);
        PerceptionService service = new PerceptionService(
                assistant, new PerceptionSafetyGuard(), registry, new ObjectMapper());

        PerceptionResult result = service.analyze(
                "平安银行的这个指标也分析一下",
                "上一轮分析上海银行近几年的拨备覆盖率",
                "[]");

        assertEquals(java.util.List.of("平安银行"), result.banks());
        assertEquals(java.util.List.of(2022, 2023, 2024), result.years());
        assertEquals(java.util.List.of("拨备覆盖率"), result.metrics());
        assertEquals(IntentType.TREND_ANALYSIS, result.intent());
    }

    @Test
    void ellipticalFollowUpInheritsMostRecentMetricInsteadOfOlderSummaryMetric() {
        PerceptionAssistant assistant = mock(PerceptionAssistant.class);
        PromptRegistry registry = mock(PromptRegistry.class);
        when(registry.get("perception.intent-classifier")).thenReturn("classifier");
        when(assistant.analyze(anyString(), anyString())).thenReturn("""
                {
                  "domain":"BANK_ANNUAL_REPORT",
                  "intent":"METRIC_QUERY",
                  "banks":["平安银行"],
                  "years":[2024],
                  "metrics":["管理费用"],
                  "outputFormat":"DEFAULT",
                  "riskLevel":"NORMAL",
                  "missingFields":[],
                  "confidence":0.91,
                  "reason":"结合历史上下文"
                }
                """);
        PerceptionService service = new PerceptionService(
                assistant, new PerceptionSafetyGuard(), registry, new ObjectMapper());

        PerceptionResult result = service.analyze(
                "平安银行的也看下",
                "较早任务：分析拨备覆盖率",
                "[{\"type\":\"AI\",\"text\":\"拨备覆盖率为250.71%\"},"
                        + "{\"type\":\"USER\",\"text\":\"查上海银行2024年管理费用\"},"
                        + "{\"type\":\"AI\",\"text\":\"上海银行2024年管理费用为12622百万元\"}]");

        assertEquals(java.util.List.of("平安银行"), result.banks());
        assertEquals(java.util.List.of("管理费用"), result.metrics());
        assertEquals(java.util.List.of(2024), result.years());
    }
}
