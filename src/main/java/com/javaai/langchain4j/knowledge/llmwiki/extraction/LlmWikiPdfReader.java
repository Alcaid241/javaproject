package com.javaai.langchain4j.knowledge.llmwiki.extraction;

import com.javaai.langchain4j.knowledge.llmwiki.model.LlmWikiPage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
public class LlmWikiPdfReader {
  public List<LlmWikiPage> read(Path path) {
    try (PDDocument document = Loader.loadPDF(path.toFile())) {
      PDFTextStripper stripper = new PDFTextStripper();
      List<LlmWikiPage> pages = new ArrayList<>();
      for (int page = 1; page <= document.getNumberOfPages(); page++) {
        stripper.setStartPage(page);
        stripper.setEndPage(page);
        String text = stripper.getText(document).replace("\u0000", "").trim();
        if (!text.isBlank()) pages.add(new LlmWikiPage(page, text));
      }
      if (pages.isEmpty()) throw new IllegalArgumentException("PDF没有可提取的文本层");
      return List.copyOf(pages);
    } catch (IOException error) {
      throw new IllegalStateException("读取PDF失败", error);
    }
  }
}
