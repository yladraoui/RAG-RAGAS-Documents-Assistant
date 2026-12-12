package org.mql.documentassistant.web;

import org.mql.documentassistant.service.RagResponse;
import org.mql.documentassistant.service.RagService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for RAG question answering.
 * Endpoint: POST /api/rag/question (JSON body)
 */
@RestController
public class RagController {

    private final RagService ragService;

    public RagController(RagService ragService) {
        this.ragService = ragService;
    }

    /**
     * Answer a question using RAG over the indexed documents.
     *
     * @param request JSON body with "question" (required) and optional
     *                "documentIds" (array of UUID strings to scope retrieval)
     * @return RagResponse with answer, sources, context, and contexts
     */
    @PostMapping("/api/rag/question")
    public RagResponse answer(@RequestBody Map<String, Object> request) {
        String question = (String) request.get("question");
        Object idsObj = request.get("documentIds");

        List<UUID> documentIds = null;
        if (idsObj instanceof List<?> idsList && !idsList.isEmpty()) {
            documentIds = idsList.stream()
                    .map(Object::toString)
                    .map(UUID::fromString)
                    .toList();
        }

        if (documentIds == null || documentIds.isEmpty()) {
            ragService.selectAllDocuments();
        } else {
            ragService.selectDocuments(documentIds.stream().collect(java.util.stream.Collectors.toSet()));
        }

        return ragService.answer(question);
    }
}
