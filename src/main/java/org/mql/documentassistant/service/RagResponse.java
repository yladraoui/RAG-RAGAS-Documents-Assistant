package org.mql.documentassistant.service;

import java.util.List;

/**
 * Response from the RAG question-answering pipeline.
 */
public record RagResponse(
        String answer,
        List<SourceReference> sources,
        String context
) {
}
