package org.mql.documentassistant.service;

import org.mql.documentassistant.model.Document;
import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Document management service: add, get, list and remove documents, plus per-document
 * chunk storage (chunks are created by {@link DocumentIngestionService} via a
 * {@link Chunker} and attached here by document id).
 *
 * <p>Depends on the {@link DocumentRepository} and {@link ChunkRepository}
 * abstractions, so either can be replaced without changing this service.
 */
@Service
public class DocumentService {

    private final DocumentRepository repository;
    private final ChunkRepository chunkRepository;

    public DocumentService(DocumentRepository repository, ChunkRepository chunkRepository) {
        this.repository = repository;
        this.chunkRepository = chunkRepository;
    }

    /**
     * Stores a document and returns it (with an assigned id if none was given).
     */
    public Document add(Document document) {
        return repository.add(document);
    }

    /**
     * Attaches chunks to the given document id.
     */
    public void storeChunks(UUID documentId, List<DocumentChunk> chunks) {
        chunkRepository.store(documentId, chunks);
    }

    /**
     * Returns the chunks for the given document id.
     */
    public List<DocumentChunk> chunksFor(UUID documentId) {
        return chunkRepository.chunksFor(documentId);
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
     * Removes the document with the given id and its chunks.
     * @return true if a document was removed.
     */
    public boolean remove(UUID id) {
        chunkRepository.removeDocument(id);
        return repository.remove(id);
    }

    /**
     * Returns the document with the given filename, if present.
     */
    public Optional<Document> findByFilename(String filename) {
        return repository.findByFilename(filename);
    }
}
