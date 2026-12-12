package org.mql.documentassistant.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A document that has been imported into the assistant.
 *
 * <p>Holds the extracted text and origin metadata. Multiple documents can be
 * managed at the same time via {@link org.mql.documentassistant.service.DocumentRepository}
 * and {@link org.mql.documentassistant.service.DocumentService}.
 */
public record Document(
        UUID id,
        String filename,
        String type,
        String text,
        long size,
        Instant uploadedAt
) {

    public Document {
        id = id == null ? UUID.randomUUID() : id;
        uploadedAt = uploadedAt == null ? Instant.now() : uploadedAt;
        size = text == null ? 0 : text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
    }

    /**
     * Creates a document from a loaded document's text and metadata.
     */
    public static Document fromLoaded(String filename, String type, Integer pageCount, String text) {
        return new Document(null, filename, type, text, 0, null);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Document document)) return false;
        return Objects.equals(id, document.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
