package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiPage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LlmWikiPdfReaderTest {
  @TempDir
  Path temp;

  @Test
  void preservesPhysicalPdfPageNumbers() throws Exception {
    Path pdf = temp.resolve("report.pdf");
    try (PDDocument document = new PDDocument()) {
      for (int i = 1; i <= 2; i++) {
        PDPage page = new PDPage(); document.addPage(page);
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
          content.beginText();
          content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
          content.newLineAtOffset(50, 700); content.showText("page " + i); content.endText();
        }
      }
      document.save(pdf.toFile());
    }
    assertThat(new LlmWikiPdfReader().read(pdf)).extracting(LlmWikiPage::number).containsExactly(1, 2);
  }
}
