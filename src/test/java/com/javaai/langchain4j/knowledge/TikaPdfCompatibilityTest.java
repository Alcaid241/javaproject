package com.javaai.langchain4j.knowledge;

import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Guards against mixing the PDFBox 2 parser module with Tika 3/PDFBox 3 at runtime. */
class TikaPdfCompatibilityTest {
    @TempDir Path temp;

    @Test void parsesPdfWithoutPdfBoxBinaryLinkageErrors() throws Exception {
        Path pdf = temp.resolve("compatibility.pdf");
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(72, 720);
                content.showText("Bank annual report compatibility test");
                content.endText();
            }
            document.save(pdf.toFile());
        }
        assertNotNull(FileSystemDocumentLoader.loadDocument(pdf, new ApacheTikaDocumentParser()));
    }
}
