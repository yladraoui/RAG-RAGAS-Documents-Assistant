package org.mql.documentassistant;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mql.documentassistant.service.DefaultDocumentLoaderRegistry;
import org.mql.documentassistant.service.DocumentImportException;
import org.mql.documentassistant.service.DocumentLoader;
import org.mql.documentassistant.service.DocumentLoaderRegistry;
import org.mql.documentassistant.service.DocxLoader;
import org.mql.documentassistant.service.LoadedDocument;
import org.mql.documentassistant.service.PdfDocumentLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the DOCX document loader using a small in-memory sample document
 * containing paragraphs and a table.
 */
class DocxLoaderTest {

    @TempDir
    Path tempDir;

    private File createSampleDocx(String filename) throws IOException {
        File docx = tempDir.resolve(filename).toFile();
        try (XWPFDocument document = new XWPFDocument();
             FileOutputStream out = new FileOutputStream(docx)) {
            XWPFParagraph p1 = document.createParagraph();
            p1.createRun().setText("First paragraph about artificial intelligence.");
            XWPFParagraph p2 = document.createParagraph();
            p2.createRun().setText("Second paragraph about retrieval augmented generation.");

            XWPFTable table = document.createTable(2, 2);
            table.getRow(0).getCell(0).setText("Item");
            table.getRow(0).getCell(1).setText("Value");
            table.getRow(1).getCell(0).setText("Projects");
            table.getRow(1).getCell(1).setText("3");

            document.write(out);
        }
        return docx;
    }

    private File createSamplePdf(String filename) throws IOException {
        File pdf = tempDir.resolve(filename).toFile();
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Hello PDF page one.");
                stream.endText();
            }
            document.save(pdf);
        }
        return pdf;
    }

    private DocumentLoaderRegistry registry() {
        return new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader(), new DocxLoader()));
    }

    @Test
    void docxLoaderSupportsDocxOnly() {
        DocumentLoader loader = new DocxLoader();
        assertTrue(loader.supports("docx"));
        assertTrue(loader.supports("DOCX"));
        assertFalse(loader.supports("pdf"));
        assertFalse(loader.supports("txt"));
    }

    @Test
    void loadsDocxPreservingParagraphsAndTable() throws IOException {
        File docx = createSampleDocx("sample.docx");

        DocumentLoader loader = new DocxLoader();
        LoadedDocument loaded = loader.load(docx);

        assertEquals("sample.docx", loaded.filename());
        assertEquals("docx", loaded.type());
        assertNull(loaded.pageCount());
        assertTrue(loaded.text().contains("First paragraph about artificial intelligence."));
        assertTrue(loaded.text().contains("Second paragraph about retrieval augmented generation."));
        assertTrue(loaded.text().contains("Item | Value"));
        assertTrue(loaded.text().contains("Projects | 3"));
        assertFalse(loaded.text().isBlank());
    }

    @Test
    void registrySelectsDocxLoaderForDocxExtension() throws IOException {
        File docx = createSampleDocx("report.docx");

        DocumentLoaderRegistry registry = registry();
        assertTrue(registry.supports("docx"));
        LoadedDocument loaded = registry.load(docx);
        assertEquals("docx", loaded.type());
        assertTrue(loaded.text().contains("First paragraph"));
    }

    @Test
    void registrySelectsPdfLoaderForPdfExtension() throws IOException {
        File pdf = createSamplePdf("doc.pdf");

        DocumentLoaderRegistry registry = registry();
        assertTrue(registry.supports("pdf"));
        LoadedDocument loaded = registry.load(pdf);
        assertEquals("pdf", loaded.type());
        assertEquals(1, loaded.pageCount());
        assertTrue(loaded.text().contains("Hello PDF page one."));
    }

    @Test
    void registryRejectsUnsupportedType() {
        DocumentLoaderRegistry registry = registry();
        assertFalse(registry.supports("xlsx"));
        assertFalse(registry.supports("txt"));
        File notSupported = tempDir.resolve("data.xls").toFile();
        assertThrows(DocumentImportException.class, () -> registry.load(notSupported));
    }

    @Test
    void rejectsMissingFile() {
        DocumentLoader loader = new DocxLoader();
        File missing = tempDir.resolve("missing.docx").toFile();
        assertThrows(DocumentImportException.class, () -> loader.load(missing));
    }
}
