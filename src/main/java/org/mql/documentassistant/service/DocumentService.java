package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Service responsible for importing a document and dividing its text into
 * overlapping chunks while preserving page references.
 *
 * <p>Delegates document reading to a {@link DocumentLoaderRegistry} (the
 * abstraction) and never instantiates a concrete loader directly.
 */
@Service
public class DocumentService {

    private final DocumentLoaderRegistry loaderRegistry;
    private final int chunkSize;
    private final int chunkOverlap;

    public DocumentService(DocumentLoaderRegistry loaderRegistry,
                           @Value("${document.chunk-size:1000}") int chunkSize,
                           @Value("${document.chunk-overlap:150}") int chunkOverlap) {
        this.loaderRegistry = loaderRegistry;
        this.chunkSize = chunkSize;
        this.chunkOverlap = chunkOverlap;
    }

    /**
     * Imports a document file, extracts its text through the configured document
     * loader, and produces overlapping chunks with metadata (source filename,
     * page number, chunk index).
     *
     * @param file the file to import
     * @return a DocumentImportResult containing filename, page count, text length,
     *         and the list of chunks
     * @throws DocumentImportException if the file type is unsupported or the file
     *         is invalid or empty
     */
    public DocumentImportResult importPdf(File file) {
        if (file == null || !file.exists()) {
            throw new DocumentImportException(
                    "File not found: " + (file == null ? "null" : file.getPath()));
        }

        String extension = extensionOf(file);
        if (!loaderRegistry.supports(extension)) {
            throw new DocumentImportException("File is not a PDF: " + file.getName());
        }

        try {
            LoadedDocument loaded = loaderRegistry.load(file);

            List<DocumentChunk> chunks = new ArrayList<>();
            int globalChunkIndex = 0;

            List<String> pages = loaded.pages();
            if (!pages.isEmpty()) {
                for (int pageIndex = 0; pageIndex < pages.size(); pageIndex++) {
                    int pageNumber = pageIndex + 1;
                    for (String chunkText : chunkText(pages.get(pageIndex))) {
                        chunks.add(new DocumentChunk(
                                chunkText, loaded.filename(), pageNumber, globalChunkIndex));
                        globalChunkIndex++;
                    }
                }
            } else {
                // Fallback: treat the whole text as a single page when per-page text
                // is not available.
                for (String chunkText : chunkText(loaded.text())) {
                    chunks.add(new DocumentChunk(
                            chunkText, loaded.filename(), 1, globalChunkIndex));
                    globalChunkIndex++;
                }
            }

            if (chunks.isEmpty()) {
                throw new DocumentImportException(
                        "Document contains no extractable text: " + loaded.filename());
            }

            return new DocumentImportResult(
                    loaded.filename(),
                    loaded.pageCount() == null ? 0 : loaded.pageCount(),
                    loaded.text(),
                    chunks
            );
        } catch (DocumentImportException e) {
            throw e;
        } catch (Exception e) {
            throw new DocumentImportException(
                    "Failed to import file: " + file.getName() + " - " + e.getMessage(), e);
        }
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

    private static String extensionOf(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    public int getChunkSize() {
        return chunkSize;
    }

    public int getChunkOverlap() {
        return chunkOverlap;
    }
}
