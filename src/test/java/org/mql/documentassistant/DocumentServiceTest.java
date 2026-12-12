package org.mql.documentassistant;

import org.junit.jupiter.api.Test;
import org.mql.documentassistant.model.Document;
import org.mql.documentassistant.model.DocumentChunk;
import org.mql.documentassistant.service.DocumentService;
import org.mql.documentassistant.service.InMemoryChunkRepository;
import org.mql.documentassistant.service.InMemoryDocumentRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the CRUD {@link DocumentService} backed by
 * {@link InMemoryDocumentRepository} and {@link InMemoryChunkRepository}.
 */
class DocumentServiceTest {

    private DocumentService service() {
        return new DocumentService(new InMemoryDocumentRepository(), new InMemoryChunkRepository());
    }

    @Test
    void addAssignsIdWhenMissing() {
        Document document = new Document(null, "a.pdf", "pdf", "text", 4, Instant.now());
        Document stored = service().add(document);

        assertNotNull(stored.id());
        assertEquals("a.pdf", stored.filename());
        assertEquals("text", stored.text());
    }

    @Test
    void addKeepsProvidedId() {
        UUID id = UUID.randomUUID();
        Document document = new Document(id, "a.pdf", "pdf", "text", 4, Instant.now());
        Document stored = service().add(document);

        assertEquals(id, stored.id());
    }

    @Test
    void getReturnsStoredDocument() {
        DocumentService service = service();
        Document stored = service.add(new Document(null, "a.pdf", "pdf", "text", 4, Instant.now()));

        assertEquals(stored, service.get(stored.id()).orElseThrow());
        assertEquals("text", service.get(stored.id()).get().text());
    }

    @Test
    void getReturnsEmptyForUnknownId() {
        assertTrue(service().get(UUID.randomUUID()).isEmpty());
    }

    @Test
    void listReturnsAllDocuments() {
        DocumentService service = service();
        service.add(new Document(null, "a.pdf", "pdf", "text a", 7, Instant.now()));
        service.add(new Document(null, "b.docx", "docx", "text b", 7, Instant.now()));

        assertEquals(2, service.list().size());
    }

    @Test
    void findByFilenameReturnsDocument() {
        DocumentService service = service();
        service.add(new Document(null, "a.pdf", "pdf", "text a", 7, Instant.now()));

        assertTrue(service.findByFilename("a.pdf").isPresent());
        assertTrue(service.findByFilename("missing.pdf").isEmpty());
    }

    @Test
    void removeDeletesDocumentAndItsChunks() {
        DocumentService service = service();
        Document stored = service.add(new Document(null, "a.pdf", "pdf", "text", 4, Instant.now()));

        List<DocumentChunk> chunks = List.of(
                new DocumentChunk(stored.id(), "chunk one", "a.pdf", 1, 0),
                new DocumentChunk(stored.id(), "chunk two", "a.pdf", 1, 1));
        service.storeChunks(stored.id(), chunks);

        assertEquals(2, service.chunksFor(stored.id()).size());
        assertTrue(service.remove(stored.id()));
        assertTrue(service.get(stored.id()).isEmpty());
        assertTrue(service.chunksFor(stored.id()).isEmpty());
        assertFalse(service.remove(stored.id()));
    }

    @Test
    void chunksForUnknownDocumentIsEmpty() {
        assertTrue(service().chunksFor(UUID.randomUUID()).isEmpty());
    }

    @Test
    void sizeComputedFromText() {
        Document document = new Document(null, "a.pdf", "pdf", "abcd", 0, null);
        Document stored = service().add(document);

        assertEquals(4, stored.size());
        assertNotNull(stored.uploadedAt());
    }
}
