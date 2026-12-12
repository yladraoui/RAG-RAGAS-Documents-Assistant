package org.mql.documentassistant.service;

import java.io.File;

/**
 * Abstraction for reading a document file into plain text with origin metadata.
 * Implementations handle a specific file type (PDF, DOCX, ...).
 *
 * <p>Business code depends on this interface (through {@link DocumentLoaderRegistry})
 * and never on a concrete loader, which keeps the ingestion path open for extension
 * (new file types) without modification (Open/Closed + Dependency Inversion).
 */
public interface DocumentLoader {

    /**
     * Whether this loader can handle a file with the given extension.
     * The extension is normalized (lowercase, without leading dot) by the registry.
     *
     * @param extension the file extension (e.g. "pdf", "docx")
     * @return true if this loader supports the extension
     */
    boolean supports(String extension);

    /**
     * Reads the file and returns its plain text plus metadata (filename, type,
     * page count when available, per-page text).
     *
     * @param file the file to load
     * @return the loaded document
     * @throws DocumentImportException if the file cannot be read or is empty
     */
    LoadedDocument load(File file) throws DocumentImportException;
}
