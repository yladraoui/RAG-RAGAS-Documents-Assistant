package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;

import java.util.List;
import java.util.UUID;

/**
 * Repository for document chunks, keyed by document id.
 */
public interface ChunkRepository {

    void store(UUID documentId, List<DocumentChunk> chunks);

    List<DocumentChunk> chunksFor(UUID documentId);

    boolean removeDocument(UUID documentId);
}
