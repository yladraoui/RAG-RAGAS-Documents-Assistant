package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Semantic search service backed by Spring AI's SimpleVectorStore.
 * Uses the local TransformersEmbeddingModel (all-MiniLM-L6-v2 ONNX, 384 dimensions)
 * for both document indexing and query embedding.
 * Chunks are accumulated across documents and can be removed per document.
 */
@Service
public class SemanticSearchService {

    private final SimpleVectorStore vectorStore;
    /** Maps a document id to the ids of the Spring AI documents created for its chunks. */
    private final Map<UUID, List<String>> documentChunkIds = new ConcurrentHashMap<>();
    /** ids of all Spring AI documents currently indexed (any document id). */
    private final List<String> indexedDocumentIds = new ArrayList<>();

    public SemanticSearchService(SimpleVectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /**
     * Indexes document chunks into the in-memory SimpleVectorStore.
     * Chunks are accumulated so that chunks from multiple documents can be
     * searched together. Each chunk is converted to a Spring AI Document carrying
     * metadata: document id, document name, page number, and chunk index.
     *
     * @param chunks the document chunks to index
     */
    public synchronized void indexDocuments(List<DocumentChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return;
        }

        List<Document> documents = chunks.stream()
                .map(chunk -> {
                    org.mql.documentassistant.model.DocumentChunk c = chunk;
                    Document doc = new Document(
                            c.content(),
                            Map.of(
                                    "documentId", c.documentId() == null ? ""
                                            : c.documentId().toString(),
                                    "documentName", c.sourceFilename(),
                                    "pageNumber", c.pageNumber(),
                                    "chunkIndex", c.chunkIndex()
                            )
                    );
                    return doc;
                })
                .collect(Collectors.toList());

        List<String> ids = new ArrayList<>();
        UUID documentId = null;
        for (int i = 0; i < documents.size(); i++) {
            Document doc = documents.get(i);
            DocumentChunk chunk = chunks.get(i);
            documentId = chunk.documentId();
            ids.add(doc.getId());
        }
        if (documentId != null) {
            documentChunkIds.computeIfAbsent(documentId, k -> new ArrayList<>()).addAll(ids);
        }
        indexedDocumentIds.addAll(ids);
        vectorStore.add(documents);
    }

    /**
     * Removes all indexed chunks belonging to the given document.
     *
     * @param documentId the document whose chunks should be removed
     */
    public synchronized void removeDocumentChunks(UUID documentId) {
        List<String> ids = documentChunkIds.remove(documentId);
        if (ids != null && !ids.isEmpty()) {
            vectorStore.delete(ids);
        }
    }

    /**
     * Performs a semantic similarity search for the given query.
     *
     * @param query the natural-language query
     * @param topK  the number of most relevant chunks to retrieve
     * @return a list of search results, ordered by relevance
     */
    public synchronized List<SearchResult> search(String query, int topK) {
        return search(query, topK, null);
    }

    /**
     * Performs a semantic similarity search for the given query, optionally
     * restricted to a set of document ids. When {@code documentIds} is null or
     * empty, all indexed documents are searched.
     *
     * @param query         the natural-language query
     * @param topK          the number of most relevant chunks to retrieve
     * @param documentIds   optional set of document ids to restrict the search to
     * @return a list of search results, ordered by relevance
     */
    public synchronized List<SearchResult> search(String query, int topK, Set<UUID> documentIds) {
        if (indexedDocumentIds.isEmpty()) {
            return List.of();
        }

        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThresholdAll()
                .build();

        List<Document> results = vectorStore.similaritySearch(request);
        if (results == null) {
            return List.of();
        }

        return results.stream()
                .map(doc -> new SearchResult(
                        doc.getText(),
                        (String) doc.getMetadata().get("documentName"),
                        toInteger(doc.getMetadata().get("pageNumber")),
                        toInteger(doc.getMetadata().get("chunkIndex")),
                        toUuid(doc.getMetadata().get("documentId")),
                        doc.getScore() != null ? doc.getScore() : 0.0
                ))
                .filter(result -> documentIds == null || documentIds.isEmpty()
                        || result.documentId() != null && documentIds.contains(result.documentId()))
                .collect(Collectors.toList());
    }

    private Integer toInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return null;
    }

    private UUID toUuid(Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString();
        if (s.isEmpty()) {
            return null;
        }
        return UUID.fromString(s);
    }

    /**
     * Result of a semantic search, containing the retrieved passage,
     * its source metadata, and a relevance score.
     */
    public record SearchResult(
            String content,
            String documentName,
            Integer pageNumber,
            Integer chunkIndex,
            UUID documentId,
            Double score
    ) {
    }
}
