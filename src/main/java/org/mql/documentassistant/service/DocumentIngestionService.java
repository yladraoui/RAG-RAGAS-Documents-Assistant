package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Service responsible for importing a document and dividing its text into
 * overlapping chunks with source metadata.
 *
 * <p>Delegates document reading to a {@link DocumentLoaderRegistry}, validation to
 * {@link DocumentValidator}, and chunking to a {@link Chunker}; it never instantiates
 * a concrete loader or chunker directly.
 */
@Service
public class DocumentIngestionService {

    private final DocumentLoaderRegistry loaderRegistry;
    private final DocumentValidator validator;
    private final Chunker chunker;

    public DocumentIngestionService(DocumentLoaderRegistry loaderRegistry,
                                    DocumentValidator validator,
                                    Chunker chunker) {
        this.loaderRegistry = loaderRegistry;
        this.validator = validator;
        this.chunker = chunker;
    }

    /**
     * Imports a PDF file. Delegates to {@link #importDocument(File)} after
     * asserting the file is a PDF.
     *
     * @param file the PDF file to import
     * @return a DocumentImportResult containing filename, page count, text length,
     *         and the list of chunks
     * @throws DocumentException one of the typed validation/import exceptions
     */
    public DocumentImportResult importPdf(File file) {
        if (file == null || !file.exists()) {
            throw new CorruptedFileException(
                    "File not found: " + (file == null ? "null" : file.getPath()));
        }
        String extension = extensionOf(file);
        if (!"pdf".equalsIgnoreCase(extension)) {
            throw new UnsupportedFileTypeException("File is not a PDF: " + file.getName());
        }
        return importDocument(file);
    }

    /**
     * Imports a supported document file (PDF or DOCX), validates it, extracts its
     * text through the configured document loader, and produces overlapping chunks
     * with metadata (source filename, page number, chunk index).
     *
     * @param file the file to import
     * @return a DocumentImportResult containing filename, page count, text length,
     *         and the list of chunks
     * @throws DocumentException one of the typed validation/import exceptions
     */
    public DocumentImportResult importDocument(File file) {
        if (file == null || !file.exists()) {
            throw new CorruptedFileException(
                    "File not found: " + (file == null ? "null" : file.getPath()));
        }

        // Size, content-type and emptiness validation (T3).
        validator.validate(file);

        try {
            LoadedDocument loaded = loaderRegistry.load(file);
            List<DocumentChunk> chunks = new ArrayList<>();
            int globalChunkIndex = 0;

            List<String> pages = loaded.pages();
            if (!pages.isEmpty()) {
                for (int pageIndex = 0; pageIndex < pages.size(); pageIndex++) {
                    int pageNumber = pageIndex + 1;
                    for (DocumentChunk chunk : chunker.chunk(pages.get(pageIndex), loaded.filename(), pageNumber)) {
                        chunks.add(new DocumentChunk(
                                null, chunk.content(), chunk.sourceFilename(),
                                chunk.pageNumber(), globalChunkIndex));
                        globalChunkIndex++;
                    }
                }
            } else {
                for (DocumentChunk chunk : chunker.chunk(loaded.text(), loaded.filename(), 1)) {
                    chunks.add(new DocumentChunk(
                            null, chunk.content(), chunk.sourceFilename(),
                            chunk.pageNumber(), globalChunkIndex));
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

    private static String extensionOf(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }
}
