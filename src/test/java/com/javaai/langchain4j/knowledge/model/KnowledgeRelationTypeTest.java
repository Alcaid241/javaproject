package com.javaai.langchain4j.knowledge.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class KnowledgeRelationTypeTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void normalizesKnownLlmAlias() throws Exception {
        ExtractedRelation relation = objectMapper.readValue("""
                {"sourceTemporaryId":"e1","targetTemporaryId":"e2","type":"PUBLISHES",
                 "evidence":"原文","confidence":0.9}
                """, ExtractedRelation.class);

        assertEquals(KnowledgeRelationType.PUBLISHED, relation.type());
    }

    @Test
    void leavesUnsupportedRelationForIngestionToDiscard() throws Exception {
        ExtractedRelation relation = objectMapper.readValue("""
                {"sourceTemporaryId":"e1","targetTemporaryId":"e2","type":"MADE_UP_RELATION",
                 "evidence":"原文","confidence":0.9}
                """, ExtractedRelation.class);

        assertNull(relation.type());
    }
}
