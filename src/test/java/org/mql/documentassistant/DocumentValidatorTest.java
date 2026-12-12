package org.mql.documentassistant;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mql.documentassistant.service.CorruptedFileException;
import org.mql.documentassistant.service.DocumentValidator;
import org.mql.documentassistant.service.EmptyDocumentException;
import org.mql.documentassistant.service.FileTooLargeException;
import org.mql.documentassistant.service.UnsupportedFileTypeException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link DocumentValidator}: allowed types, size limits, content
 * type matching, and per-file-count limits, with typed exceptions and status codes.
 */
class DocumentValidatorTest {

    @TempDir
    Path tempDir;

    private File createValidPdf(String filename) throws IOException {
        File pdf = tempDir.resolve(filename).toFile();
        try (PDDocument document = new PDDocument()) {
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            try (var stream = new org.apache.pdfbox.pdmodel.PDPageContentStream(document, document.getPage(0))) {
                stream.beginText();
                stream.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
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

    private DocumentValidator validator() {
        return new DocumentValidator(10485760, 5);
    }

    private DocumentValidator smallValidator(long maxFileSize, int maxFiles) {
        return new DocumentValidator(maxFileSize, maxFiles);
    }

    @Test
    void acceptsValidPdf() throws IOException {
        validator().validate(createValidPdf("valid.pdf"));
    }

    @Test
    void acceptsValidDocx() throws IOException {
        validator().validate(createValidDocx("valid.docx"));
    }

    @Test
    void acceptsCaseInsensitiveExtensions() throws IOException {
        validator().validate(createValidPdf("UPPER.PDF"));
        validator().validate(createValidDocx("UPPER.DOCX"));
    }

    @Test
    void rejectsUnsupportedExtension() throws IOException {
        File txt = writeBytes("document.txt", "not a document");
        DocumentValidator v = validator();
        UnsupportedFileTypeException ex = assertThrows(UnsupportedFileTypeException.class,
                () -> v.validate(txt));
        assertEquals(415, ex.getStatusCode());
        assertTrue(ex.getUserMessage().contains("txt"));
    }

    @Test
    void rejectsContentTypeMismatch() throws IOException {
        // .pdf extension but plain-text content (no %PDF magic bytes)
        File pdf = writeBytes("fake.pdf", "this is not a pdf");
        DocumentValidator v = validator();
        UnsupportedFileTypeException ex = assertThrows(UnsupportedFileTypeException.class,
                () -> v.validate(pdf));
        assertEquals(415, ex.getStatusCode());
    }

    @Test
    void rejectsOversizedFile() throws IOException {
        File big = writeBytes("big.pdf", new byte[200]);
        DocumentValidator v = smallValidator(100, 5);
        FileTooLargeException ex = assertThrows(FileTooLargeException.class,
                () -> v.validate(big));
        assertEquals(413, ex.getStatusCode());
    }

    @Test
    void rejectsEmptyFile() throws IOException {
        File empty = tempDir.resolve("empty.pdf").toFile();
        Files.createFile(empty.toPath());
        DocumentValidator v = validator();
        EmptyDocumentException ex = assertThrows(EmptyDocumentException.class,
                () -> v.validate(empty));
        assertEquals(422, ex.getStatusCode());
    }

    @Test
    void rejectsMissingFile() {
        DocumentValidator v = validator();
        CorruptedFileException ex = assertThrows(CorruptedFileException.class,
                () -> v.validate(tempDir.resolve("missing.pdf").toFile()));
        assertEquals(400, ex.getStatusCode());
    }

    @Test
    void rejectsNullFile() {
        DocumentValidator v = validator();
        CorruptedFileException ex = assertThrows(CorruptedFileException.class,
                () -> v.validate((File) null));
        assertEquals(400, ex.getStatusCode());
    }

    @Test
    void rejectsTooManyFiles() throws IOException {
        File f1 = createValidPdf("a.pdf");
        File f2 = createValidPdf("b.pdf");
        File f3 = createValidPdf("c.pdf");
        DocumentValidator v = smallValidator(10485760, 2);
        FileTooLargeException ex = assertThrows(FileTooLargeException.class,
                () -> v.validate(List.of(f1, f2, f3)));
        assertEquals(413, ex.getStatusCode());
    }

    @Test
    void acceptsUpToMaxFiles() throws IOException {
        DocumentValidator v = smallValidator(10485760, 2);
        v.validate(List.of(createValidPdf("a.pdf"), createValidPdf("b.pdf")));
    }

    @Test
    void validatesEachFileInList() throws IOException {
        File good = createValidPdf("good.pdf");
        File bad = writeBytes("bad.txt", "x");
        DocumentValidator v = validator();
        UnsupportedFileTypeException ex = assertThrows(UnsupportedFileTypeException.class,
                () -> v.validate(List.of(good, bad)));
        assertEquals(415, ex.getStatusCode());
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
