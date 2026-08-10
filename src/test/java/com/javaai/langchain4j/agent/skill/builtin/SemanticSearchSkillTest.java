package com.javaai.langchain4j.agent.skill.builtin;

import com.javaai.langchain4j.agent.perception.PerceptionResult;
import com.javaai.langchain4j.agent.skill.SkillContext;
import com.javaai.langchain4j.knowledge.evidence.EvidenceSource;
import com.javaai.langchain4j.knowledge.evidence.HybridKnowledgeRetriever;
import com.javaai.langchain4j.knowledge.evidence.KnowledgeEvidence;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SemanticSearchSkillTest {

    @Test
    void searchesUploadedKnowledgeWithCurrentUserId() {
        HybridKnowledgeRetriever retriever = mock(HybridKnowledgeRetriever.class);
        when(retriever.searchDetailed(7L, "招商银行年报", 8)).thenReturn(
                new HybridKnowledgeRetriever.RetrievalResult(List.of(
                        new KnowledgeEvidence("e1", EvidenceSource.NEO4J, "招商银行年报.pdf",
                                "营业收入相关原文", 0.95, Map.of())), false, false));

        SemanticSearchSkill skill = new SemanticSearchSkill(retriever);
        SkillContext context = new SkillContext("task-1", 7L, 9L, "招商银行年报",
                mock(PerceptionResult.class), null, Map.of());

        var result = skill.execute(null, context);

        assertThat(result.success()).isTrue();
        assertThat(result.evidence()).containsExactly("营业收入相关原文");
        assertThat(result.data()).containsEntry("graphUnavailable", false);
    }
}
