package org.mql.documentassistant.service;

import org.mql.documentassistant.model.Document;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for managing imported documents.
 *
 * <p>Implemented in-memory today; a database-backed implementation can replace
 * it without changing any dependent code (Dependency Inversion).
 */
public interface DocumentRepository {

    /**
     * Stores a document and returns it (with an assigned id if none was given).
     */
    Document add(Document document);

    /**
     * Returns the document with the given id, if present.
     */
    Optional<Document> get(UUID id);

    /**
     * Returns all stored documents.
     */
    List<Document> list();

    /**
     * Removes the document with the given id.
     * @return true if a document was removed.
     */
    boolean remove(UUID id);

    /**
     * Returns the document with the given filename, if present.
     */
    Optional<Document> findByFilename(String filename);
}
