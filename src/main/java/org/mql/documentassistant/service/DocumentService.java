package org.mql.documentassistant.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Service responsible for extracting text from a PDF document page by page
 * and dividing it into overlapping chunks while preserving page references.
 */
@Service
public class DocumentService {

    private final int chunkSize;
    private final int chunkOverlap;

    public DocumentService(@Value("${document.chunk-size:1000}") int chunkSize,
                           @Value("${document.chunk-overlap:150}") int chunkOverlap) {
        this.chunkSize = chunkSize;
        this.chunkOverlap = chunkOverlap;
    }

    /**
     * Imports a PDF file, extracts text page by page, and produces overlapping
     * chunks with metadata (source filename, page number, chunk index).
     *
     * @param pdfFile the PDF file to import
     * @return a DocumentImportResult containing filename, page count, text length,
     *         and the list of chunks
     * @throws DocumentImportException if the file is invalid or empty
     */
    public DocumentImportResult importPdf(File pdfFile) {
        if (pdfFile == null || !pdfFile.exists()) {
            throw new DocumentImportException("PDF file not found: " + (pdfFile == null ? "null" : pdfFile.getPath()));
        }
        if (!pdfFile.getName().toLowerCase().endsWith(".pdf")) {
            throw new DocumentImportException("File is not a PDF: " + pdfFile.getName());
        }

        try (PDDocument document = Loader.loadPDF(pdfFile)) {
            int pageCount = document.getNumberOfPages();
            if (pageCount == 0) {
                throw new DocumentImportException("PDF document has no pages: " + pdfFile.getName());
            }

            StringBuilder fullText = new StringBuilder();
            List<DocumentChunk> chunks = new ArrayList<>();
            int globalChunkIndex = 0;

            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                int pageNumber = pageIndex + 1;
                String pageText = extractPageText(document, pageIndex);
                fullText.append(pageText).append("\n");

                List<String> pageChunks = chunkText(pageText);
                for (String chunkText : pageChunks) {
                    chunks.add(new DocumentChunk(chunkText, pdfFile.getName(), pageNumber, globalChunkIndex));
                    globalChunkIndex++;
                }
            }

            if (chunks.isEmpty()) {
                throw new DocumentImportException("PDF document contains no extractable text: " + pdfFile.getName());
            }

            return new DocumentImportResult(
                    pdfFile.getName(),
                    pageCount,
                    fullText.toString(),
                    chunks
            );
        } catch (DocumentImportException e) {
            throw e;
        } catch (IOException e) {
            throw new DocumentImportException("Failed to read PDF file: " + pdfFile.getName() + " - " + e.getMessage(), e);
        }
    }

    private String extractPageText(PDDocument document, int pageIndex) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(pageIndex + 1);
        stripper.setEndPage(pageIndex + 1);
        return stripper.getText(document);
    }

    private List<String> chunkText(String text) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return chunks;
        }

        int start = 0;
        int textLength = text.length();
        while (start < textLength) {
            int end = Math.min(start + chunkSize, textLength);
            chunks.add(text.substring(start, end));
            if (end >= textLength) {
                break;
            }
            start = end - chunkOverlap;
            if (start < 0) {
                start = 0;
            }
        }
        return chunks;
    }

    public int getChunkSize() {
        return chunkSize;
    }

    public int getChunkOverlap() {
        return chunkOverlap;
    }
}
