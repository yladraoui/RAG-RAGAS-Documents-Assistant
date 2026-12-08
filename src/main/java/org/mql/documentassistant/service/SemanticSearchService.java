package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Semantic search service backed by Spring AI's SimpleVectorStore.
 * Uses the local TransformersEmbeddingModel (all-MiniLM-L6-v2 ONNX, 384 dimensions)
 * for both document indexing and query embedding.
 * All data is kept in memory — no external vector database.
 */
@Service
public class SemanticSearchService {

    private final SimpleVectorStore vectorStore;
    private final List<String> indexedDocumentIds = new ArrayList<>();

    public SemanticSearchService(SimpleVectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /**
     * Indexes document chunks into the in-memory SimpleVectorStore.
     * Replaces any previously indexed document chunks so only the active document
     * is searched. Each chunk is converted to a Spring AI Document carrying metadata:
     * document name, page number, and chunk index.
     *
     * @param chunks the document chunks to index
     */
    public synchronized void indexDocuments(List<DocumentChunk> chunks) {
        if (!indexedDocumentIds.isEmpty()) {
            vectorStore.delete(new ArrayList<>(indexedDocumentIds));
            indexedDocumentIds.clear();
        }

        if (chunks == null || chunks.isEmpty()) {
            return;
        }

        List<Document> documents = chunks.stream()
                .map(chunk -> new Document(
                        chunk.getContent(),
                        Map.of(
                                "documentName", chunk.getSourceFilename(),
                                "pageNumber", chunk.getPageNumber(),
                                "chunkIndex", chunk.getChunkIndex()
                        )
                ))
                .collect(Collectors.toList());

        documents.forEach(doc -> indexedDocumentIds.add(doc.getId()));
        vectorStore.add(documents);
    }

    /**
     * Performs a semantic similarity search for the given query.
     * The query is embedded with the same local ONNX model used for indexing.
     *
     * @param query the natural-language query
     * @param topK  the number of most relevant chunks to retrieve
     * @return a list of search results, ordered by relevance
     */
    public synchronized List<SearchResult> search(String query, int topK) {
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
                        doc.getScore() != null ? doc.getScore() : 0.0
                ))
                .collect(Collectors.toList());
    }

    private Integer toInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return null;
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
            Double score
    ) {
    }
}
