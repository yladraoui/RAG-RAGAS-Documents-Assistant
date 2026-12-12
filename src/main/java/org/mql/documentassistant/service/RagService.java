package org.mql.documentassistant.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * RAG (Retrieval-Augmented Generation) question-answering service.
 *
 * Workflow:
 *  1. Receive the user's question.
 *  2. Retrieve top-K relevant chunks via the Retriever, constrained by a
 *     character budget so prompts stay within Groq context limits.
 *  3. Construct a contextual prompt from retrieved passages.
 *  4. Send the question + context to the cloud LLM via ChatClient (with 429 retry).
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
    private static final int MAX_CONTEXT_CHARS = 4000;

    private final ChatService chatService;
    private final Retriever retriever;

    public RagService(ChatService chatService, Retriever retriever) {
        this.chatService = chatService;
        this.retriever = retriever;
    }

    /**
     * Returns the currently selected document ids for scoped retrieval.
     * When empty or null, all indexed documents are searched.
     */
    public Set<UUID> getSelectedDocumentIds() {
        return selectedDocumentIds == null ? Set.of() : Set.copyOf(selectedDocumentIds);
    }

    /**
     * Selects which documents a question applies to. Passing null or an empty
     * set means all indexed documents are searched.
     *
     * @param documentIds the document ids to restrict retrieval to, or null for all
     */
    public void selectDocuments(Set<UUID> documentIds) {
        this.selectedDocumentIds = documentIds == null || documentIds.isEmpty()
                ? null : new LinkedHashSet<>(documentIds);
    }

    /**
     * Selects all indexed documents (clears any scoping).
     */
    public void selectAllDocuments() {
        this.selectedDocumentIds = null;
    }

    private Set<UUID> selectedDocumentIds;

    /**
     * Answers a user question using RAG over the indexed documents.
     *
     * @param question the user's natural-language question
     * @return a RagResponse containing the answer, source references, and context
     * @throws IllegalStateException if no document has been indexed yet
     */
    public RagResponse answer(String question) {
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("Question must not be empty.");
        }
        if (!chatService.hasApiKey()) {
            throw new IllegalStateException("Please enter your Groq API key first.");
        }

        // Step 1-3: Retrieve top-k relevant chunks within char budget and build context
        List<SemanticSearchService.SearchResult> results =
                retriever.retrieve(question, TOP_K, MAX_CONTEXT_CHARS, selectedDocumentIds);

        if (results.isEmpty()) {
            return new RagResponse(
                    "I could not find any relevant information in the document to answer your question.",
                    List.of(),
                    "",
                    List.of()
            );
        }

        String context = buildContext(results);
        List<SourceReference> sources = buildSources(results);
        List<String> contexts = results.stream()
                .map(SemanticSearchService.SearchResult::content)
                .toList();

        // Step 4-5: Send contextual prompt to the LLM and get grounded answer
        String answer = toPlainText(generateAnswer(question, context));

        if (answer == null || answer.trim().isEmpty()) {
            answer = "The AI model could not generate an answer at this time. Please try again.";
        }

        return new RagResponse(answer, sources, context, contexts);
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
                7. Respond in plain text ONLY. Do NOT use any Markdown formatting (no **bold**, *italics*, # headings, backticks, or markdown tables). Use simple sentences and plain dashes (-) if listing items.

                DOCUMENT CONTEXT:
                """;

        String userPrompt = systemPrompt + context +
                "\nQUESTION: " + question + "\n\n" +
                "Answer in plain text based only on the context above:";

        return chatService.sendPrompt(userPrompt);
    }

    /**
     * Converts any residual Markdown formatting in the model output into clean,
     * readable plain text for display in the desktop UI.
     */
    public String toPlainText(String text) {
        if (text == null) {
            return null;
        }
        String result = text.replace("\r\n", "\n");

        // Strip <think>...</think> blocks if present
        int thinkEnd = result.lastIndexOf("</think>");
        if (result.contains("<think>") && thinkEnd >= 0) {
            result = result.substring(thinkEnd + "</think>".length());
        }

        // Remove fenced code block delimiters while keeping inner text
        result = result.replaceAll("(?m)^```[a-zA-Z0-9_-]*\\s*$", "");
        result = result.replaceAll("`([^`]+)`", "$1");

        // Convert Markdown links [label](url) -> label
        result = result.replaceAll("\\[([^\\]]+)]\\([^)]+\\)", "$1");

        // Strip headings (# Title) and blockquotes (> quote)
        result = result.replaceAll("(?m)^#{1,6}\\s+", "");
        result = result.replaceAll("(?m)^>\\s?", "");

        // Remove horizontal rules and Markdown table separator rows
        result = result.replaceAll("(?m)^\\s*([-*_]){3,}\\s*$", "");
        result = result.replaceAll("(?m)^\\s*\\|?(?:\\s*:?-+:?\\s*\\|)+\\s*:?-*:?\\s*\\|?\\s*$", "");

        // Normalize bullet markers (* or +) to plain dash (-)
        result = result.replaceAll("(?m)^(\\s*)[*+]\\s+", "$1- ");

        // Remove bold, italic, and strikethrough markers
        result = result.replaceAll("\\*\\*(.+?)\\*\\*", "$1");
        result = result.replaceAll("__(.+?)__", "$1");
        result = result.replaceAll("(?<!\\w)\\*([^*\\n]+?)\\*(?!\\w)", "$1");
        result = result.replaceAll("(?<!\\w)_([^_\\n]+?)_(?!\\w)", "$1");
        result = result.replaceAll("~~(.+?)~~", "$1");

        // Collapse excessive blank lines
        result = result.replaceAll("\\n{3,}", "\n\n").trim();
        return result;
    }
}
