package org.mql.documentassistant.model;

import java.util.Objects;
import java.util.UUID;

/**
 * A single text chunk produced from a document, carrying metadata about its origin
 * (document id, source file, page number, chunk index).
 *
 * @param documentId the id of the document this chunk belongs to, {@code null} until
 *                   the chunk is assigned to a stored document
 * @param content    the chunk text
 * @param sourceFilename the source file name
 * @param pageNumber the page number the chunk comes from, if known
 * @param chunkIndex the sequential index of the chunk within the document
 */
public record DocumentChunk(
        UUID documentId,
        String content,
        String sourceFilename,
        Integer pageNumber,
        int chunkIndex
) {
    public DocumentChunk {
        Objects.requireNonNull(content, "content must not be null");
        Objects.requireNonNull(sourceFilename, "sourceFilename must not be null");
    }

    /**
     * Returns a copy of this chunk assigned to the given document.
     */
    public DocumentChunk assignedTo(UUID documentId) {
        return new DocumentChunk(documentId, content, sourceFilename, pageNumber, chunkIndex);
    }

    @Override
    public String toString() {
        return "DocumentChunk[doc=" + documentId + ", page=" + pageNumber + ", chunk=" + chunkIndex
                + ", file=" + sourceFilename + ", length=" + content.length() + "]";
    }
}
