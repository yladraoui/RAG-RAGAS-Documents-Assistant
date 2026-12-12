package org.mql.documentassistant.service;

import org.mql.documentassistant.service.SemanticSearchService.SearchResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Default {@link Retriever} implementation backed by the local
 * {@link SemanticSearchService} (ONNX embeddings + SimpleVectorStore).
 * <p>
 * Applies a character budget on top of semantic search: chunks are taken in
 * relevance order until adding another chunk would exceed
 * {@code maxContextChars}, keeping the prompt within Groq's context limits.
 */
@Service
public class DefaultRetriever implements Retriever {

    private final SemanticSearchService semanticSearchService;

    public DefaultRetriever(SemanticSearchService semanticSearchService) {
        this.semanticSearchService = semanticSearchService;
    }

    @Override
    public List<SearchResult> retrieve(String query, int topK, int maxContextChars) {
        return retrieve(query, topK, maxContextChars, null);
    }

    @Override
    public List<SearchResult> retrieve(String query, int topK, int maxContextChars,
                                       Set<UUID> documentIds) {
        if (query == null || query.trim().isEmpty()) {
            return List.of();
        }
        if (topK <= 0 || maxContextChars <= 0) {
            return List.of();
        }

        List<SearchResult> results = semanticSearchService.search(query, topK, documentIds);
        if (results.isEmpty()) {
            return List.of();
        }

        List<SearchResult> withinBudget = new ArrayList<>();
        int totalChars = 0;

        for (SearchResult result : results) {
            int chunkChars = result.content() == null ? 0 : result.content().length();
            if (!withinBudget.isEmpty() && totalChars + chunkChars > maxContextChars) {
                break;
            }
            withinBudget.add(result);
            totalChars += chunkChars;
        }

        return withinBudget;
    }
}
