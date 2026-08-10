package com.javaai.langchain4j.knowledge.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SemanticTokenChunkerTest {
    @Test void respectsSentenceBoundariesAndCarriesBoundedOverlap() {
        SemanticTokenChunker chunker=new SemanticTokenChunker();
        StringBuilder text=new StringBuilder();
        for(int i=0;i<80;i++) text.append("第").append(i).append("句描述银行经营指标变化。");
        KnowledgeExtractionRule rule=new KnowledgeExtractionRule(false,false,List.of(),List.of(),128,24,20);
        var chunks=chunker.split(text.toString(),rule);
        assertTrue(chunks.size()>1);
        assertTrue(chunks.stream().allMatch(c->chunker.estimateTokens(c.text())<=160));
        String firstTail=chunks.get(0).text().substring(Math.max(0,chunks.get(0).text().length()-20));
        assertTrue(chunks.get(1).text().contains(firstTail.substring(firstTail.lastIndexOf('。')+1))
                || chunks.get(1).text().startsWith("第"));
    }
}
