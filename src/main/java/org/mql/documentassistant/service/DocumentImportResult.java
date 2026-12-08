package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;

import java.util.List;

/**
 * Result of importing a PDF document.
 */
public class DocumentImportResult {

    private final String filename;
    private final int pageCount;
    private final String fullText;
    private final int textLength;
    private final List<DocumentChunk> chunks;

    public DocumentImportResult(String filename, int pageCount, String fullText, List<DocumentChunk> chunks) {
        this.filename = filename;
        this.pageCount = pageCount;
        this.fullText = fullText;
        this.textLength = fullText == null ? 0 : fullText.length();
        this.chunks = chunks;
    }

    public String getFilename() {
        return filename;
    }

    public int getPageCount() {
        return pageCount;
    }

    public String getText() {
        return fullText;
    }

    public int getTextLength() {
        return textLength;
    }

    public List<DocumentChunk> getChunks() {
        return chunks;
    }

    public int getChunkCount() {
        return chunks.size();
    }
}
