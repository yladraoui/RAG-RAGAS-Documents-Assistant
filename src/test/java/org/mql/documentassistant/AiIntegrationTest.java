package org.mql.documentassistant;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mql.documentassistant.config.AppConfig;
import org.mql.documentassistant.service.ChatService;
import org.mql.documentassistant.service.EmbeddingService;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformers.TransformersEmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test verifying Spring AI bean wiring and AI models:
 *  - ChatService wired with OpenAI-compatible Groq chat model (llama-3.3-70b-versatile)
 *  - EmbeddingModel wired with local in-process TransformersEmbeddingModel (all-MiniLM-L6-v2, 384 dimensions)
 *  - SimpleVectorStore wired cleanly without bean conflicts
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, classes = AppConfig.class)
class AiIntegrationTest {

    @Autowired
    private ChatService chatService;

    @Autowired
    private EmbeddingService embeddingService;

    @Autowired
    private EmbeddingModel embeddingModel;

    @Autowired
    private SimpleVectorStore simpleVectorStore;

    @Test
    void contextLoadsWithTransformersEmbeddingAndSimpleVectorStore() {
        assertNotNull(chatService);
        assertNotNull(embeddingService);
        assertNotNull(simpleVectorStore);
        assertInstanceOf(TransformersEmbeddingModel.class, embeddingModel,
                "Expected local TransformersEmbeddingModel bean rather than OpenAiEmbeddingModel");
    }

    @Test
    void rejectsChatWhenApiKeyNotConfigured() {
        if (!chatService.hasApiKey()) {
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> chatService.sendPrompt("Hello"));
            assertEquals("Please enter your Groq API key first.", ex.getMessage());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GROQ_API_KEY", matches = ".+")
    void chatModelGeneratesResponse() {
        chatService.setGroqApiKey(System.getenv("GROQ_API_KEY"));
        String answer = chatService.sendPrompt("Say hello in one word.");
        assertNotNull(answer);
        assertFalse(answer.isBlank());
        System.out.println("Groq LLM response: " + answer);
    }

    @Test
    void embeddingModelGenerates384Dimensions() {
        List<Float> vector = embeddingService.embed("Hello world");
        assertNotNull(vector);
        assertFalse(vector.isEmpty());
        System.out.println("Embedding dimensions: " + vector.size());
        assertEquals(384, vector.size());
    }

    @Test
    void embeddingDimensionReports384() {
        assertEquals(384, embeddingService.dimension());
    }
}
