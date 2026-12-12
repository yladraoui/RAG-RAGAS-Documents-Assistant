package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class InMemoryChunkRepository implements ChunkRepository {

    private final Map<UUID, List<DocumentChunk>> chunksByDocument = new HashMap<>();

    @Override
    public void store(UUID documentId, List<DocumentChunk> chunks) {
        chunksByDocument.put(documentId, new ArrayList<>(chunks));
    }

    @Override
    public List<DocumentChunk> chunksFor(UUID documentId) {
        List<DocumentChunk> chunks = chunksByDocument.get(documentId);
        return chunks == null ? List.of() : new ArrayList<>(chunks);
    }

    @Override
    public boolean removeDocument(UUID documentId) {
        return chunksByDocument.remove(documentId) != null;
    }
}
