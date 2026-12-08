package org.mql.documentassistant.model;

/**
 * A single text chunk produced from a PDF document, carrying metadata
 * about its origin (source file, page number, chunk index).
 */
public class DocumentChunk {

    private final String content;
    private final String sourceFilename;
    private final int pageNumber;
    private final int chunkIndex;

    public DocumentChunk(String content, String sourceFilename, int pageNumber, int chunkIndex) {
        this.content = content;
        this.sourceFilename = sourceFilename;
        this.pageNumber = pageNumber;
        this.chunkIndex = chunkIndex;
    }

    public String getContent() {
        return content;
    }

    public String getSourceFilename() {
        return sourceFilename;
    }

    public int getPageNumber() {
        return pageNumber;
    }

    public int getChunkIndex() {
        return chunkIndex;
    }

    @Override
    public String toString() {
        return "DocumentChunk[page=" + pageNumber + ", chunk=" + chunkIndex
                + ", file=" + sourceFilename + ", length=" + content.length() + "]";
    }
}
