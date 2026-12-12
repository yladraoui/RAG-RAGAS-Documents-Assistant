package org.mql.documentassistant;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mql.documentassistant.model.Document;
import org.mql.documentassistant.service.DocumentException;
import org.mql.documentassistant.service.DocumentImportResult;
import org.mql.documentassistant.service.DocumentIngestionService;
import org.mql.documentassistant.service.DocumentLoaderRegistry;
import org.mql.documentassistant.service.DefaultDocumentLoaderRegistry;
import org.mql.documentassistant.service.DocumentService;
import org.mql.documentassistant.service.DocumentValidator;
import org.mql.documentassistant.service.DocxLoader;
import org.mql.documentassistant.service.DefaultChunker;
import org.mql.documentassistant.service.InMemoryChunkRepository;
import org.mql.documentassistant.service.InMemoryDocumentRepository;
import org.mql.documentassistant.service.PdfDocumentLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the multi-file upload business logic: each file is validated, loaded and
 * stored independently, producing a per-file result so one bad file does not block
 * the others.
 */
class MultiFileUploadTest {

    @TempDir
    Path tempDir;

    private File createValidPdf(String filename) throws IOException {
        File pdf = tempDir.resolve(filename).toFile();
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            try (PDPageContentStream stream = new PDPageContentStream(document, document.getPage(0))) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Valid PDF content.");
                stream.endText();
            }
            document.save(pdf);
        }
        return pdf;
    }

    private File createValidDocx(String filename) throws IOException {
        File docx = tempDir.resolve(filename).toFile();
        try (XWPFDocument document = new XWPFDocument();
             FileOutputStream out = new FileOutputStream(docx)) {
            document.createParagraph().createRun().setText("Valid DOCX content.");
            document.write(out);
        }
        return docx;
    }

    private DocumentIngestionService ingestionService() {
        DocumentLoaderRegistry registry = new DefaultDocumentLoaderRegistry(
                List.of(new PdfDocumentLoader(), new DocxLoader()));
        return new DocumentIngestionService(registry, new DocumentValidator(10485760, 5), new DefaultChunker(1000, 150));
    }

    private DocumentIngestionService smallSizeService() {
        DocumentLoaderRegistry registry = new DefaultDocumentLoaderRegistry(
                List.of(new PdfDocumentLoader(), new DocxLoader()));
        return new DocumentIngestionService(registry, new DocumentValidator(1000, 5), new DefaultChunker(1000, 150));
    }

    // Processes files the same way the upload handler does: validate, ingest, store.
    private Map<String, Object> uploadAll(List<File> files, DocumentIngestionService ingestion) {
        DocumentService documentService = new DocumentService(new InMemoryDocumentRepository(), new InMemoryChunkRepository());

        List<String> successes = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (File file : files) {
            try {
                DocumentImportResult result = ingestion.importDocument(file);
                Document document = Document.fromLoaded(
                        result.getFilename(),
                        result.getFilename().toLowerCase().endsWith(".docx") ? "docx" : "pdf",
                        result.getPageCount(), result.getText());
                documentService.add(document);
                successes.add(result.getFilename());
            } catch (DocumentException ex) {
                errors.add(file.getName() + " [" + ex.getStatusCode() + "]: " + ex.getUserMessage());
            }
        }
        Map<String, Object> outcome = new LinkedHashMap<>();
        outcome.put("successes", successes);
        outcome.put("errors", errors);
        outcome.put("documents", documentService.list());
        return outcome;
    }

    @SuppressWarnings("unchecked")
    private List<String> successes(Map<String, Object> outcome) {
        return (List<String>) outcome.get("successes");
    }

    @SuppressWarnings("unchecked")
    private List<String> errors(Map<String, Object> outcome) {
        return (List<String>) outcome.get("errors");
    }

    @SuppressWarnings("unchecked")
    private List<Document> documents(Map<String, Object> outcome) {
        return (List<Document>) outcome.get("documents");
    }

    @Test
    void importsValidPdfAndDocxTogether() throws IOException {
        File pdf = createValidPdf("a.pdf");
        File docx = createValidDocx("b.docx");

        Map<String, Object> outcome = uploadAll(List.of(pdf, docx), ingestionService());

        assertEquals(2, successes(outcome).size());
        assertTrue(errors(outcome).isEmpty());
        assertEquals(2, documents(outcome).size());
    }

    @Test
    void oneBadFileDoesNotBlockTheOthers() throws IOException {
        File pdf = createValidPdf("a.pdf");
        File docx = createValidDocx("b.docx");
        File txt = writeBytes("bad.txt", "not a document");

        Map<String, Object> outcome = uploadAll(List.of(pdf, txt, docx), ingestionService());

        assertEquals(2, successes(outcome).size());
        assertEquals(1, errors(outcome).size());
        assertTrue(errors(outcome).get(0).startsWith("bad.txt"));
        assertEquals(2, documents(outcome).size());
    }

    @Test
    void rejectsUnsupportedType() throws IOException {
        File pdf = createValidPdf("a.pdf");
        File xls = writeBytes("data.xls", new byte[20]);

        Map<String, Object> outcome = uploadAll(List.of(pdf, xls), ingestionService());

        assertEquals(1, successes(outcome).size());
        assertEquals(1, errors(outcome).size());
        assertTrue(errors(outcome).get(0).contains("415"));
    }

    @Test
    void rejectsOversizedFile() throws IOException {
        File big = writeBytes("big.pdf", new byte[2000]); // validator maxFileSize = 1000

        Map<String, Object> outcome = uploadAll(List.of(big), smallSizeService());

        assertTrue(successes(outcome).isEmpty());
        assertEquals(1, errors(outcome).size());
        assertTrue(errors(outcome).get(0).contains("413"));
    }

    @Test
    void rejectsEmptyFile() throws IOException {
        File pdf = createValidPdf("a.pdf");
        File empty = tempDir.resolve("empty.pdf").toFile();
        Files.createFile(empty.toPath());

        Map<String, Object> outcome = uploadAll(List.of(pdf, empty), ingestionService());

        assertEquals(1, successes(outcome).size());
        assertEquals(1, errors(outcome).size());
        assertTrue(errors(outcome).get(0).contains("422"));
    }

    @Test
    void rejectsMissingFile() {
        Map<String, Object> outcome = uploadAll(
                List.of(tempDir.resolve("missing.pdf").toFile()), ingestionService());

        assertTrue(successes(outcome).isEmpty());
        assertEquals(1, errors(outcome).size());
        assertTrue(errors(outcome).get(0).contains("400"));
    }

    @Test
    void contentTypeMismatchRejected() throws IOException {
        File fake = writeBytes("fake.pdf", "this is not really a pdf".getBytes());

        Map<String, Object> outcome = uploadAll(List.of(fake), ingestionService());

        assertTrue(successes(outcome).isEmpty());
        assertEquals(1, errors(outcome).size());
        assertTrue(errors(outcome).get(0).contains("415"));
    }

    private File writeBytes(String filename, byte[] content) throws IOException {
        File file = tempDir.resolve(filename).toFile();
        Files.write(file.toPath(), content);
        return file;
    }

    private File writeBytes(String filename, String content) throws IOException {
        return writeBytes(filename, content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
