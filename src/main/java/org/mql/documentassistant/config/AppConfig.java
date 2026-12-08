package org.mql.documentassistant.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration for the desktop application.
 * Enables auto-configuration (Spring AI OpenAI-compatible chat + local Transformers ONNX embeddings)
 * and component scanning so that @Service beans are registered.
 * Builds a ChatClient from the auto-configured ChatModel (Groq llama-3.3-70b-versatile)
 * and a SimpleVectorStore backed by the local TransformersEmbeddingModel (all-MiniLM-L6-v2).
 */
@Configuration
@EnableAutoConfiguration
@ComponentScan(basePackages = "org.mql.documentassistant")
public class AppConfig {

    /**
     * Builds a ChatClient backed by the auto-configured OpenAI-compatible ChatModel.
     */
    @Bean
    public ChatClient chatClient(ChatModel chatModel) {
        return ChatClient.create(chatModel);
    }

    /**
     * Builds an in-memory SimpleVectorStore backed by the local in-process
     * TransformersEmbeddingModel (all-MiniLM-L6-v2 ONNX, 384 dimensions).
     */
    @Bean
    public SimpleVectorStore simpleVectorStore(TransformersEmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }
}
