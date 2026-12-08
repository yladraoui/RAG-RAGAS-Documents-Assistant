package org.mql.documentassistant.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mql.documentassistant.model.extraction.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Structured information extraction service.
 *
 * Extracts useful information from imported PDF content using the configured LLM
 * (via Spring AI ChatClient) and returns structured JSON results. Supports four
 * extraction categories: key concepts, technologies, important dates, and main conclusions.
 *
 * The LLM receives document content as context and returns structured JSON.
 * Malformed responses are handled gracefully; missing information is not
 * invented. Page references are preserved where the LLM provides them.
 */
@Service
public class ExtractionService {

    private final ChatClient chatClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ExtractionService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Extracts structured information from document content for the given category.
     *
     * @param content   the document content to extract from
     * @param category  the extraction category
     * @return an ExtractionResultDto containing parsed results or error information
     */
    public ExtractionResultDto extract(String content, ExtractionCategory category) {
        if (content == null || content.trim().isEmpty()) {
            return ExtractionResultDto.builder()
                    .category(category)
                    .parsedSuccessfully(false)
                    .parseError("Document content is empty.")
                    .rawJson("")
                    .build();
        }

        String systemPrompt = buildSystemPrompt(category);
        String userPrompt = buildUserPrompt(content, category);

        String rawResponse = chatClient.prompt()
                .system(systemPrompt)
                .user(userPrompt)
                .call()
                .content();

        return parseResponse(category, rawResponse);
    }

    private String buildSystemPrompt(ExtractionCategory category) {
        return switch (category) {
            case KEY_CONCEPTS -> """
                    You are an information extraction assistant. Extract key concepts and their
                    definitions from the supplied document context.

                    Return valid JSON only, with this exact structure:
                    {
                      "concepts": [
                        {"concept": "name", "definition": "brief definition", "pageNumber": 1}
                      ]
                    }

                    Rules:
                    - Extract only concepts actually mentioned in the context.
                    - If a concept has no clear page reference, use pageNumber: null.
                    - Do not invent concepts or definitions.
                    - If no concepts are found, return an empty concepts array.
                    - Return ONLY the JSON object, no markdown formatting, no extra text.
                    """;
            case TECHNOLOGIES -> """
                    You are an information extraction assistant. Extract technologies and tools
                    mentioned in the supplied document context.

                    Return valid JSON only, with this exact structure:
                    {
                      "technologies": [
                        {"technology": "name", "pageNumber": 1}
                      ]
                    }

                    Rules:
                    - Extract only technologies actually mentioned in the context.
                    - If a technology has no clear page reference, use pageNumber: null.
                    - Do not invent technologies.
                    - If no technologies are found, return an empty technologies array.
                    - Return ONLY the JSON object, no markdown formatting, no extra text.
                    """;
            case IMPORTANT_DATES -> """
                    You are an information extraction assistant. Extract important dates from
                    the supplied document context.

                    Return valid JSON only, with this exact structure:
                    {
                      "dates": [
                        {"date": "2024-01-15", "description": "what happened", "pageNumber": 1}
                      ]
                    }

                    Rules:
                    - Extract only dates actually mentioned in the context.
                    - If a date has no clear page reference, use pageNumber: null.
                    - Do not invent dates.
                    - If no dates are found, return an empty dates array.
                    - Return ONLY the JSON object, no markdown formatting, no extra text.
                    """;
            case MAIN_CONCLUSIONS -> """
                    You are an information extraction assistant. Extract main conclusions from
                    the supplied document context.

                    Return valid JSON only, with this exact structure:
                    {
                      "conclusions": [
                        {"conclusion": "conclusion text", "pageNumber": 1}
                      ]
                    }

                    Rules:
                    - Extract only conclusions actually stated in the context.
                    - If a conclusion has no clear page reference, use pageNumber: null.
                    - Do not invent conclusions.
                    - If no conclusions are found, return an empty conclusions array.
                    - Return ONLY the JSON object, no markdown formatting, no extra text.
                    """;
        };
    }

    private String buildUserPrompt(String content, ExtractionCategory category) {
        return "DOCUMENT CONTEXT:\n" + content + "\n\nExtract the " + category.getDisplayName().toLowerCase() + " from the context above.";
    }

    private ExtractionResultDto parseResponse(ExtractionCategory category, String rawResponse) {
        String cleaned = cleanJsonResponse(rawResponse);

        try {
            if (cleaned.isEmpty()) {
                return ExtractionResultDto.builder()
                        .category(category)
                        .parsedSuccessfully(false)
                        .parseError("Model returned an empty JSON response.")
                        .rawJson(rawResponse)
                        .build();
            }

            JsonNode root = objectMapper.readTree(cleaned);
            if (!root.isObject()) {
                return ExtractionResultDto.builder()
                        .category(category)
                        .parsedSuccessfully(false)
                        .parseError("Expected a JSON object response.")
                        .rawJson(rawResponse)
                        .build();
            }

            switch (category) {
                case KEY_CONCEPTS -> {
                    List<ConceptDto> concepts = parseConcepts(root);
                    return ExtractionResultDto.builder()
                            .category(category)
                            .concepts(concepts)
                            .parsedSuccessfully(true)
                            .parseError(null)
                            .rawJson(cleaned)
                            .build();
                }
                case TECHNOLOGIES -> {
                    List<TechnologyDto> technologies = parseTechnologies(root);
                    return ExtractionResultDto.builder()
                            .category(category)
                            .technologies(technologies)
                            .parsedSuccessfully(true)
                            .parseError(null)
                            .rawJson(cleaned)
                            .build();
                }
                case IMPORTANT_DATES -> {
                    List<DateDto> dates = parseDates(root);
                    return ExtractionResultDto.builder()
                            .category(category)
                            .dates(dates)
                            .parsedSuccessfully(true)
                            .parseError(null)
                            .rawJson(cleaned)
                            .build();
                }
                case MAIN_CONCLUSIONS -> {
                    List<ConclusionDto> conclusions = parseConclusions(root);
                    return ExtractionResultDto.builder()
                            .category(category)
                            .conclusions(conclusions)
                            .parsedSuccessfully(true)
                            .parseError(null)
                            .rawJson(cleaned)
                            .build();
                }
            }
        } catch (JsonProcessingException e) {
            return ExtractionResultDto.builder()
                    .category(category)
                    .parsedSuccessfully(false)
                    .parseError("Failed to parse JSON response: " + e.getMessage())
                    .rawJson(rawResponse)
                    .build();
        }

        return ExtractionResultDto.builder()
                .category(category)
                .parsedSuccessfully(false)
                .parseError("Unknown extraction category: " + category)
                .rawJson(rawResponse)
                .build();
    }

    private String cleanJsonResponse(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        // Strip <think>...</think> reasoning blocks if emitted by a reasoning model
        int thinkEnd = trimmed.lastIndexOf("</think>");
        if (trimmed.contains("<think>") && thinkEnd >= 0) {
            trimmed = trimmed.substring(thinkEnd + "</think>".length()).trim();
        }
        // Remove markdown code fences if present
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        // Find the first { and last } to extract JSON object
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1);
        }
        return trimmed;
    }

    private List<ConceptDto> parseConcepts(JsonNode root) {
        List<ConceptDto> concepts = new ArrayList<>();
        JsonNode array = root.path("concepts");
        if (array.isArray()) {
            for (JsonNode node : array) {
                String concept = safeText(node, "concept");
                String definition = safeText(node, "definition");
                Integer page = safeInt(node, "pageNumber");
                concepts.add(new ConceptDto(concept, definition, page));
            }
        }
        return concepts;
    }

    private List<TechnologyDto> parseTechnologies(JsonNode root) {
        List<TechnologyDto> technologies = new ArrayList<>();
        JsonNode array = root.path("technologies");
        if (array.isArray()) {
            for (JsonNode node : array) {
                String technology = safeText(node, "technology");
                Integer page = safeInt(node, "pageNumber");
                technologies.add(new TechnologyDto(technology, page));
            }
        }
        return technologies;
    }

    private List<DateDto> parseDates(JsonNode root) {
        List<DateDto> dates = new ArrayList<>();
        JsonNode array = root.path("dates");
        if (array.isArray()) {
            for (JsonNode node : array) {
                String date = safeText(node, "date");
                String description = safeText(node, "description");
                Integer page = safeInt(node, "pageNumber");
                dates.add(new DateDto(date, description, page));
            }
        }
        return dates;
    }

    private List<ConclusionDto> parseConclusions(JsonNode root) {
        List<ConclusionDto> conclusions = new ArrayList<>();
        JsonNode array = root.path("conclusions");
        if (array.isArray()) {
            for (JsonNode node : array) {
                String conclusion = safeText(node, "conclusion");
                Integer page = safeInt(node, "pageNumber");
                conclusions.add(new ConclusionDto(conclusion, page));
            }
        }
        return conclusions;
    }

    private String safeText(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull()) {
            return null;
        }
        return child.asText();
    }

    private Integer safeInt(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull() || !child.canConvertToInt()) {
            return null;
        }
        return child.asInt();
    }
}
