package org.mql.documentassistant.service;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Simple in-memory vector store using cosine similarity.
 * Stores documents alongside their EmbeddingGemma embeddings in memory.
 * No external vector database or persistent storage.
 */
class InMemoryVectorStore {

    private final EmbeddingModel embeddingModel;
    private final List<Document> documents = new ArrayList<>();
    private final List<float[]> embeddings = new ArrayList<>();

    InMemoryVectorStore(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    void add(List<Document> docs) {
        for (Document doc : docs) {
            float[] embedding = embeddingModel.embed(doc.getText());
            documents.add(doc);
            embeddings.add(embedding);
        }
    }

    List<ScoredDocument> similaritySearch(String query, int topK) {
        if (documents.isEmpty()) {
            return List.of();
        }

        float[] queryEmbedding = embeddingModel.embed(query);

        List<ScoredDocument> scored = IntStream.range(0, documents.size())
                .mapToObj(i -> new ScoredDocument(
                        documents.get(i),
                        cosineSimilarity(queryEmbedding, embeddings.get(i))
                ))
                .sorted(Comparator.comparingDouble((ScoredDocument s) -> s.score).reversed())
                .limit(Math.min(topK, documents.size()))
                .collect(Collectors.toList());

        return scored;
    }

    private double cosineSimilarity(float[] a, float[] b) {
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dotProduct += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * A document paired with its similarity score.
     */
    record ScoredDocument(Document document, double score) {
    }
}
