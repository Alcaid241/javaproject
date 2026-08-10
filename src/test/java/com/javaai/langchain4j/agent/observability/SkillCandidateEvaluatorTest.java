package com.javaai.langchain4j.agent.observability;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SkillCandidateEvaluatorTest {
    @Test void recommendsSuccessfulMultiStepTokenHeavyWorkflow() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(),eq("exec"))).thenReturn(List.of(
                row("knowledge.graph.query",300),row("finance.metric.validate",200),
                row("finance.average-growth.workflow",400)));
        SkillCandidate candidate=new SkillCandidateEvaluator(jdbc,new ObjectMapper()).evaluateAndPersist("exec");
        assertTrue(candidate.recommended());
        assertTrue(candidate.score()>=0.65);
        assertEquals(3,candidate.workflow().size());
        verify(jdbc).update(anyString(),any(Object[].class));
    }
    private Map<String,Object> row(String skill,int tokens){return Map.of("skill_id",skill,
            "status","COMPLETED","duration_ms",100,"input_tokens",tokens,"output_tokens",50);}
}
