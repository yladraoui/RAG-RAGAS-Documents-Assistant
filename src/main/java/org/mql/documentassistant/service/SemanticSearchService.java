package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Semantic search service backed by an in-memory vector store.
 * Uses EmbeddingGemma for both document indexing and query embedding.
 * All data is kept in memory — no external vector database.
 */
@Service
public class SemanticSearchService {

    private final InMemoryVectorStore vectorStore;

    public SemanticSearchService(EmbeddingModel embeddingModel) {
        this.vectorStore = new InMemoryVectorStore(embeddingModel);
    }

    /**
     * Indexes document chunks into the in-memory vector store.
     * Each chunk is converted to a Spring AI Document carrying metadata:
     * document name, page number, and chunk index.
     *
     * @param chunks the document chunks to index
     */
    public void indexDocuments(List<DocumentChunk> chunks) {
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

        vectorStore.add(documents);
    }

    /**
     * Performs a semantic similarity search for the given query.
     * The query is embedded with the same EmbeddingGemma model used for indexing.
     *
     * @param query the natural-language query
     * @param topK  the number of most relevant chunks to retrieve
     * @return a list of search results, ordered by relevance
     */
    public List<SearchResult> search(String query, int topK) {
        List<InMemoryVectorStore.ScoredDocument> scored =
                vectorStore.similaritySearch(query, topK);

        return scored.stream()
                .map(sd -> new SearchResult(
                        sd.document().getText(),
                        (String) sd.document().getMetadata().get("documentName"),
                        (Integer) sd.document().getMetadata().get("pageNumber"),
                        (Integer) sd.document().getMetadata().get("chunkIndex"),
                        sd.score()
                ))
                .collect(Collectors.toList());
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
