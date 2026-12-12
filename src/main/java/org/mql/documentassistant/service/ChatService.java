package org.mql.documentassistant.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Service managing the Groq OpenAI-compatible ChatClient in memory.
 * Supports setting the Groq API key at runtime from the UI without
 * requiring external environment variables or config files.
 * <p>
 * Groq 429 (rate limit) errors are retried with exponential backoff so that
 * transient rate limiting does not fail user requests outright.
 */
@Service
public class ChatService {

    private static final String GROQ_BASE_URL = "https://api.groq.com/openai";
    private static final double DEFAULT_TEMPERATURE = 0.1;
    private static final int MAX_RETRIES = 3;

    private final AtomicReference<ChatClient> chatClientRef = new AtomicReference<>();
    private final String model;
    private volatile boolean apiKeyConfigured;

    public ChatService(
            ChatClient chatClient,
            @Value("${spring.ai.openai.api-key:not-set}") String initialApiKey,
            @Value("${spring.ai.openai.chat.options.model:llama-3.3-70b-versatile}") String model) {
        this.chatClientRef.set(chatClient);
        this.model = model;
        this.apiKeyConfigured = isRealKey(initialApiKey);
    }

    /**
     * Configures a new Groq ChatClient in memory using the supplied API key.
     *
     * @param apiKey the Groq API key
     */
    public void setGroqApiKey(String apiKey) {
        if (!isRealKey(apiKey)) {
            throw new IllegalArgumentException("Groq API key must not be empty.");
        }

        OpenAiApi openAiApi = OpenAiApi.builder()
                .baseUrl(GROQ_BASE_URL)
                .apiKey(apiKey.trim())
                .build();

        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(model)
                .temperature(DEFAULT_TEMPERATURE)
                .build();

        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .openAiApi(openAiApi)
                .defaultOptions(options)
                .build();

        chatClientRef.set(ChatClient.create(chatModel));
        apiKeyConfigured = true;
    }

    public boolean hasApiKey() {
        return apiKeyConfigured;
    }

    public ChatClient getChatClient() {
        if (!apiKeyConfigured) {
            throw new IllegalStateException("Please enter your Groq API key first.");
        }
        return chatClientRef.get();
    }

    /**
     * Sends a prompt to the chat model and returns the generated text.
     * Groq 429 (rate limit) errors are retried with exponential backoff.
     *
     * @param prompt the user prompt
     * @return the model-generated response
     * @throws RuntimeException if the request still fails after MAX_RETRIES attempts
     */
    public String sendPrompt(String prompt) {
        return sendPromptWithRetry(prompt, MAX_RETRIES);
    }

    private String sendPromptWithRetry(String prompt, int maxRetries) {
        int attempt = 0;
        while (true) {
            try {
                return getChatClient().prompt()
                        .user(prompt)
                        .call()
                        .content();
            } catch (Exception e) {
                attempt++;
                if (isRateLimitError(e) && attempt <= maxRetries) {
                    sleepWithBackoff(attempt);
                    continue;
                }
                throw e;
            }
        }
    }

    private boolean isRateLimitError(Exception e) {
        String message = e.getMessage() != null ? e.getMessage() : "";
        String cause = e.getCause() != null && e.getCause().getMessage() != null
                ? e.getCause().getMessage() : "";
        String combined = (message + " " + cause).toLowerCase();
        return combined.contains("429")
                || combined.contains("rate limit")
                || combined.contains("too many requests");
    }

    private void sleepWithBackoff(int attempt) {
        try {
            long backoffMillis = (long) Math.pow(2, attempt) * 1000;
            Thread.sleep(backoffMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted during retry backoff", e);
        }
    }

    private boolean isRealKey(String key) {
        return key != null && !key.isBlank() && !"not-set".equalsIgnoreCase(key.trim());
    }
}
