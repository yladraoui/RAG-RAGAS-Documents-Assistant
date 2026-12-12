package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;

import java.util.List;

/**
 * Splits a document's text into overlapping chunks with source metadata.
 */
public interface Chunker {

    /**
     * Chunks the given text into overlapping pieces.
     *
     * @param text      the text to chunk
     * @param filename  the source file name
     * @param pageNumber the page number the text comes from, if known
     * @return the list of chunks (documentId is {@code null}; assign before storing)
     */
    List<DocumentChunk> chunk(String text, String filename, Integer pageNumber);
}
