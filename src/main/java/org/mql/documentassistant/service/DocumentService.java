package org.mql.documentassistant.service;

import org.mql.documentassistant.model.Document;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Document management service: add, get, list and remove documents.
 *
 * <p>Depends on the {@link DocumentRepository} abstraction, so a database-backed
 * repository can replace the in-memory one without changing this service or any
 * caller (Dependency Inversion).
 */
@Service
public class DocumentService {

    private final DocumentRepository repository;

    public DocumentService(DocumentRepository repository) {
        this.repository = repository;
    }

    /**
     * Stores a document and returns it (with an assigned id if none was given).
     */
    public Document add(Document document) {
        return repository.add(document);
    }

    /**
     * Returns the document with the given id, if present.
     */
    public Optional<Document> get(UUID id) {
        return repository.get(id);
    }

    /**
     * Returns all stored documents.
     */
    public List<Document> list() {
        return repository.list();
    }

    /**
     * Removes the document with the given id.
     * @return true if a document was removed.
     */
    public boolean remove(UUID id) {
        return repository.remove(id);
    }

    /**
     * Returns the document with the given filename, if present.
     */
    public Optional<Document> findByFilename(String filename) {
        return repository.findByFilename(filename);
    }
}
