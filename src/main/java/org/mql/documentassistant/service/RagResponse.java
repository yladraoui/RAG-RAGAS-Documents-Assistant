package org.mql.documentassistant.service;

import java.util.List;

/**
 * Response from the RAG question-answering pipeline.
 *
 * <p>Backward compatible: existing fields {@code answer}, {@code sources} and
 * {@code context} are unchanged. The new {@code contexts} array exposes the
 * retrieved chunk texts actually sent to the LLM, enabling external RAG
 * evaluation (e.g., RAGAS).
 */
public record RagResponse(
        String answer,
        List<SourceReference> sources,
        String context,
        List<String> contexts
) {
}
