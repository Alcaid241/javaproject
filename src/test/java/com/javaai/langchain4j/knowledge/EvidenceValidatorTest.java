package com.javaai.langchain4j.knowledge;

import com.javaai.langchain4j.agent.perception.*;
import com.javaai.langchain4j.agent.planning.*;
import com.javaai.langchain4j.agent.skill.*;
import com.javaai.langchain4j.knowledge.metric.MetricNormalizationResult;
import com.javaai.langchain4j.knowledge.validation.EvidenceValidationSkill;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;

class EvidenceValidatorTest {
    @Test void rejectsAnswerGenerationWithoutEvidence() {
        var perception=new PerceptionResult(true,false,DomainType.BANK_ANNUAL_REPORT,IntentType.METRIC_QUERY,
                List.of("工商银行"),List.of(2024),List.of("不良贷款率"),OutputFormat.DEFAULT,RiskLevel.NORMAL,
                List.of(),1,"test",null);
        var context=new SkillContext("e1",1L,2L,"问题",perception,
                new MetricNormalizationResult(List.of(),List.of(),List.of(),List.of()),Map.of());
        var task=new AtomicTask("s1",TaskType.CITATION_VALIDATE,"校验证据",Map.of(),List.of(),
                "evidence.validate",0,true,"有证据",TaskStatus.PENDING);
        SkillResult result=new EvidenceValidationSkill().execute(task,context);
        assertThat(result.success()).isFalse();
        assertThat(result.error()).contains("未检索到");
    }
}
