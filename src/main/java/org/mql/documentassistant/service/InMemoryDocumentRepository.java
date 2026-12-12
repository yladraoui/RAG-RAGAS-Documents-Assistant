package org.mql.documentassistant.service;

import org.mql.documentassistant.model.Document;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory implementation of {@link DocumentRepository}.
 * Keeps all documents in a concurrent map; data is lost when the application
 * stops (no persistence yet).
 */
@Repository
public class InMemoryDocumentRepository implements DocumentRepository {

    private final Map<UUID, Document> documents = new ConcurrentHashMap<>();

    @Override
    public Document add(Document document) {
        Document stored = new Document(
                document.id(),
                document.filename(),
                document.type(),
                document.text(),
                document.size(),
                document.uploadedAt()
        );
        documents.put(stored.id(), stored);
        return stored;
    }

    @Override
    public Optional<Document> get(UUID id) {
        return Optional.ofNullable(documents.get(id));
    }

    @Override
    public List<Document> list() {
        return new ArrayList<>(documents.values());
    }

    @Override
    public boolean remove(UUID id) {
        return documents.remove(id) != null;
    }

    @Override
    public Optional<Document> findByFilename(String filename) {
        return documents.values().stream()
                .filter(d -> filename.equals(d.filename()))
                .findFirst();
    }
}
