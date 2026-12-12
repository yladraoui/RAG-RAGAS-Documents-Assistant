package org.mql.documentassistant.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * PDF document loader based on Apache PDFBox.
 * Extracts text page by page, preserving reading order and page boundaries.
 */
@Service
public class PdfDocumentLoader implements DocumentLoader {

    private static final String TYPE = "pdf";

    @Override
    public boolean supports(String extension) {
        return TYPE.equalsIgnoreCase(extension);
    }

    @Override
    public LoadedDocument load(File file) throws DocumentImportException {
        if (file == null || !file.exists()) {
            throw new DocumentImportException(
                    "File not found: " + (file == null ? "null" : file.getPath()));
        }

        try (PDDocument document = Loader.loadPDF(file)) {
            int pageCount = document.getNumberOfPages();
            if (pageCount == 0) {
                throw new DocumentImportException(
                        "PDF document has no pages: " + file.getName());
            }

            List<String> pages = new ArrayList<>(pageCount);
            StringBuilder fullText = new StringBuilder();

            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                String pageText = extractPageText(document, pageIndex);
                pages.add(pageText);
                fullText.append(pageText).append("\n");
            }

            String text = fullText.toString();
            if (text == null || text.trim().isEmpty()) {
                throw new EmptyDocumentException(
                        "PDF document contains no extractable text: " + file.getName());
            }

            return new LoadedDocument(file.getName(), TYPE, pageCount, text, pages);
        } catch (DocumentImportException e) {
            throw e;
        } catch (IOException e) {
            throw new DocumentImportException(
                    "Failed to read PDF file: " + file.getName() + " - " + e.getMessage(), e);
        }
    }

    private String extractPageText(PDDocument document, int pageIndex) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(pageIndex + 1);
        stripper.setEndPage(pageIndex + 1);
        return stripper.getText(document);
    }
}
