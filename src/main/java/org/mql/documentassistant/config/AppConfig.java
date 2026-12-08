package org.mql.documentassistant.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration for the desktop application.
 * Enables auto-configuration (Spring AI Ollama starters) and component scanning
 * so that @Service beans (ChatService, EmbeddingService, ...) are registered.
 * Builds a ChatClient from the auto-configured ChatModel (Ollama qwen3.5:0.8b).
 */
@Configuration
@EnableAutoConfiguration
@ComponentScan(basePackages = "org.mql.documentassistant")
public class AppConfig {

    /**
     * Builds a ChatClient backed by the auto-configured Ollama chat model.
     */
    @Bean
    public ChatClient chatClient(ChatModel chatModel) {
        return ChatClient.create(chatModel);
    }
}
