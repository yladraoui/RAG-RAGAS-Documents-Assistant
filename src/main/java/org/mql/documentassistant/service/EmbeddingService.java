package org.mql.documentassistant.service;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service that generates embeddings for text input using the local in-process
 * ONNX model (all-MiniLM-L6-v2, 384 dimensions) via Spring AI's EmbeddingModel abstraction.
 */
@Service
public class EmbeddingService {

    private final EmbeddingModel embeddingModel;

    public EmbeddingService(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    /**
     * Generates an embedding vector for the given text.
     *
     * @param text the input text
     * @return the embedding vector as a list of floats
     */
    public List<Float> embed(String text) {
        EmbeddingResponse response = embeddingModel.embedForResponse(List.of(text));
        float[] output = response.getResults().get(0).getOutput();
        return java.util.stream.IntStream.range(0, output.length)
                .mapToObj(i -> output[i])
                .collect(Collectors.toList());
    }

    /**
     * Returns the embedding dimension by embedding a probe text.
     *
     * @return the number of dimensions in the embedding vector
     */
    public int dimension() {
        return embed("probe").size();
    }
}
