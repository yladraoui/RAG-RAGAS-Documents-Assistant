package org.mql.documentassistant.service;

import java.util.List;

/**
 * Result of loading a document: plain text plus origin metadata.
 *
 * @param filename   the original file name
 * @param type       the document type (e.g. "pdf", "docx")
 * @param pageCount  the number of pages when known, {@code null} otherwise
 * @param text       the full extracted text
 * @param pages      per-page text (may be empty when not available)
 */
public record LoadedDocument(
        String filename,
        String type,
        Integer pageCount,
        String text,
        List<String> pages
) {
    public LoadedDocument {
        pages = pages == null ? List.of() : pages;
    }
}
