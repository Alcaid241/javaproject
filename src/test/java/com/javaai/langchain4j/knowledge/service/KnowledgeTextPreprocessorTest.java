package com.javaai.langchain4j.knowledge.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeTextPreprocessorTest {
    @Test void cleansRepeatedHeadersAndAppliesExplicitSectionRule() {
        KnowledgeTextPreprocessor processor=new KnowledgeTextPreprocessor(new AnnualReportSectionSelector(),600,80,40);
        String text="Report Header\n".repeat(4)+"Overview\nintro\n\nTarget Chapter\n"
                + "Revenue increased with sufficient supporting detail. ".repeat(20);
        KnowledgeExtractionRule rule=new KnowledgeExtractionRule(false,false,List.of("Target Chapter"),
                List.of(),600,80,40);
        var prepared=processor.prepare(text,rule);
        assertFalse(prepared.text().contains("Report Header"));
        assertTrue(prepared.text().startsWith("Target Chapter"));
        assertTrue(prepared.sectionRuleApplied());
    }
}
