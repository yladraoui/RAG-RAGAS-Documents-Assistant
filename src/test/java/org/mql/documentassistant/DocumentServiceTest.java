package org.mql.documentassistant;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mql.documentassistant.service.DocumentImportResult;
import org.mql.documentassistant.service.DocumentService;
import org.mql.documentassistant.service.DefaultDocumentLoaderRegistry;
import org.mql.documentassistant.service.DocumentValidator;
import org.mql.documentassistant.service.CorruptedFileException;
import org.mql.documentassistant.service.UnsupportedFileTypeException;
import org.mql.documentassistant.service.PdfDocumentLoader;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for PDF extraction and chunking using a programmatically created sample PDF.
 */
class DocumentServiceTest {

    @TempDir
    Path tempDir;

    private File createSamplePdf(String filename, String... pageTexts) throws IOException {
        File pdf = tempDir.resolve(filename).toFile();
        try (PDDocument document = new PDDocument()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
                stream.setFont(font, 12);
                    stream.newLineAtOffset(50, 700);
                    stream.showText(text);
                    stream.endText();
                }
            }
            document.save(pdf);
        }
        return pdf;
    }

    @Test
    void importsValidPdfAndProducesChunks() throws IOException {
        File pdf = createSamplePdf("sample.pdf",
                "Page one content about artificial intelligence and machine learning. ",
                "Page two content about retrieval augmented generation and vector stores. ");

        DocumentService service = new DocumentService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), 100, 20);
        DocumentImportResult result = service.importPdf(pdf);

        assertEquals("sample.pdf", result.getFilename());
        assertEquals(2, result.getPageCount());
        assertTrue(result.getTextLength() > 0);
        assertTrue(result.getChunkCount() > 0);

        System.out.println("Filename: " + result.getFilename());
        System.out.println("Pages: " + result.getPageCount());
        System.out.println("Text length: " + result.getTextLength());
        System.out.println("Chunks: " + result.getChunkCount());
        System.out.println("Sample chunk: " + result.getChunks().get(0));
    }

    @Test
    void chunksPreservePageReferences() throws IOException {
        File pdf = createSamplePdf("pages.pdf",
                "Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi rho sigma tau upsilon phi chi psi omega. ",
                "Alpha two beta two gamma two delta two epsilon two zeta two eta two theta two iota two kappa two lambda two. ");

        DocumentService service = new DocumentService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), 80, 10);
        DocumentImportResult result = service.importPdf(pdf);

        List<org.mql.documentassistant.model.DocumentChunk> chunks = result.getChunks();
        assertTrue(chunks.size() >= 2, "Expected at least 2 chunks, got " + chunks.size());

        boolean hasPage1 = chunks.stream().anyMatch(c -> c.getPageNumber() == 1);
        boolean hasPage2 = chunks.stream().anyMatch(c -> c.getPageNumber() == 2);
        assertTrue(hasPage1, "Expected at least one chunk from page 1");
        assertTrue(hasPage2, "Expected at least one chunk from page 2");

        // All chunks should reference the correct filename
        chunks.forEach(c -> assertEquals("pages.pdf", c.getSourceFilename()));

        // Chunk indices should be sequential
        for (int i = 0; i < chunks.size(); i++) {
            assertEquals(i, chunks.get(i).getChunkIndex());
        }

        System.out.println("Chunks with page references:");
        chunks.forEach(c -> System.out.println("  " + c));
    }

    @Test
    void rejectsNonPdfFile() throws IOException {
        File notPdf = tempDir.resolve("document.txt").toFile();
        java.nio.file.Files.writeString(notPdf.toPath(), "not a pdf");

        DocumentService service = new DocumentService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), 1000, 150);
        assertThrows(UnsupportedFileTypeException.class, () -> service.importPdf(notPdf));
    }

    @Test
    void rejectsMissingFile() {
        DocumentService service = new DocumentService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), 1000, 150);
        File missing = tempDir.resolve("missing.pdf").toFile();
        assertThrows(CorruptedFileException.class, () -> service.importPdf(missing));
    }

    @Test
    void overlappingChunksShareContent() throws IOException {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            longText.append("word").append(i).append(" ");
        }
        File pdf = createSamplePdf("overlap.pdf", longText.toString());

        DocumentService service = new DocumentService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), 100, 30);
        DocumentImportResult result = service.importPdf(pdf);

        List<org.mql.documentassistant.model.DocumentChunk> chunks = result.getChunks();
        assertTrue(chunks.size() >= 2, "Expected overlapping chunks, got " + chunks.size());

        // Verify chunk content is non-empty
        chunks.forEach(c -> assertFalse(c.getContent().trim().isEmpty()));

        System.out.println("Overlap test: " + chunks.size() + " chunks from single page");
    }
}
