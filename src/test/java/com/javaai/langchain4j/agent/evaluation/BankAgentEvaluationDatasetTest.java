package com.javaai.langchain4j.agent.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;

class BankAgentEvaluationDatasetTest {
    @Test void containsAllRequiredFailureAndBusinessScenarios() throws Exception {
        var stream=getClass().getResourceAsStream("/evaluation/bank-agent-cases.json");
        var cases=new ObjectMapper().readTree(stream);
        Set<String> ids=new HashSet<>(); cases.forEach(item->ids.add(item.get("id").asText()));
        assertThat(ids).containsExactlyInAnyOrder("single-metric","bank-compare","year-trend","metric-alias",
                "scope-conflict","empty-knowledge","neo4j-down","llm-timeout","deleted-document","domain-block");
    }
}
