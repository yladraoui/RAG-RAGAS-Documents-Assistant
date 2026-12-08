package org.mql.documentassistant.service;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Service that sends prompts to the configured OpenAI-compatible chat model
 * (Groq llama-3.3-70b-versatile) using Spring AI's ChatClient abstraction.
 */
@Service
public class ChatService {

    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Sends a prompt to the chat model and returns the generated text.
     *
     * @param prompt the user prompt
     * @return the model-generated response
     */
    public String sendPrompt(String prompt) {
        return chatClient.prompt()
                .user(prompt)
                .call()
                .content();
    }
}
