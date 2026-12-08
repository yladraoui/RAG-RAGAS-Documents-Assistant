package org.mql.documentassistant.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * RAG (Retrieval-Augmented Generation) question-answering service.
 *
 * Workflow:
 *  1. Receive the user's question.
 *  2. Search the vector store using semantic similarity (top-3).
 *  3. Construct a contextual prompt from retrieved passages.
 *  4. Send the question + context to the cloud LLM via ChatClient.
 *  5. Generate a grounded answer with programmatic citations.
 *
 * The system prompt instructs the LLM to answer only using the supplied
 * context, avoid inventing facts, and clearly state when information is
 * insufficient. Citations are generated programmatically from chunk metadata
 * — the LLM never invents page numbers or document references.
 */
@Service
public class RagService {

    private static final int TOP_K = 3;

    private final ChatClient chatClient;
    private final SemanticSearchService semanticSearchService;

    public RagService(ChatClient chatClient, SemanticSearchService semanticSearchService) {
        this.chatClient = chatClient;
        this.semanticSearchService = semanticSearchService;
    }

    /**
     * Answers a user question using RAG over the indexed document.
     *
     * @param question the user's natural-language question
     * @return a RagResponse containing the answer, source references, and context
     * @throws IllegalStateException if no document has been indexed yet
     */
    public RagResponse answer(String question) {
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("Question must not be empty.");
        }

        // Step 1-3: Retrieve top-k relevant chunks and build context
        List<SemanticSearchService.SearchResult> results =
                semanticSearchService.search(question, TOP_K);

        if (results.isEmpty()) {
            return new RagResponse(
                    "I could not find any relevant information in the document to answer your question.",
                    List.of(),
                    ""
            );
        }

        String context = buildContext(results);
        List<SourceReference> sources = buildSources(results);

        // Step 4-5: Send contextual prompt to the LLM and get grounded answer
        String answer = generateAnswer(question, context);

        if (answer == null || answer.trim().isEmpty()) {
            answer = "The AI model could not generate an answer at this time. Please try again.";
        }

        return new RagResponse(answer, sources, context);
    }

    private String buildContext(List<SemanticSearchService.SearchResult> results) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < results.size(); i++) {
            SemanticSearchService.SearchResult r = results.get(i);
            sb.append("[").append(i + 1).append("] ")
              .append("Source: ").append(r.documentName())
              .append(", page ").append(r.pageNumber())
              .append(":\n")
              .append(r.content())
              .append("\n\n");
        }
        return sb.toString();
    }

    private List<SourceReference> buildSources(List<SemanticSearchService.SearchResult> results) {
        return results.stream()
                .map(r -> new SourceReference(
                        r.documentName(),
                        r.pageNumber(),
                        r.chunkIndex(),
                        r.content()
                ))
                .collect(Collectors.toList());
    }

    private String generateAnswer(String question, String context) {
        String systemPrompt = """
                You are a helpful assistant answering questions about a document.

                RULES:
                1. Answer ONLY using the supplied document context below.
                2. Do NOT invent facts, page numbers, or document references.
                3. If the context does not contain sufficient information, clearly state that.
                4. Distinguish what is in the document from what is uncertain.
                5. Provide concise and understandable answers.
                6. Do not cite page numbers or sources that are not in the context.

                DOCUMENT CONTEXT:
                """;

        String userPrompt = systemPrompt + context +
                "\nQUESTION: " + question + "\n\n" +
                "Answer based only on the context above:";

        return chatClient.prompt()
                .user(userPrompt)
                .call()
                .content();
    }
}
