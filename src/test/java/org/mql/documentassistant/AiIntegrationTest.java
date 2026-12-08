package org.mql.documentassistant;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mql.documentassistant.config.AppConfig;
import org.mql.documentassistant.service.ChatService;
import org.mql.documentassistant.service.EmbeddingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test verifying that both Ollama models work from Java:
 *  - qwen3.5:0.8b generates a text response
 *  - embeddinggemma generates a 768-dimensional vector
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, classes = AppConfig.class)
class AiIntegrationTest {

    @Autowired
    private ChatService chatService;

    @Autowired
    private EmbeddingService embeddingService;

    @Test
    void chatModelGeneratesResponse() {
        String answer = chatService.sendPrompt("Say hello in one word.");
        assertNotNull(answer);
        assertFalse(answer.isBlank());
        System.out.println("Qwen response: " + answer);
    }

    @Test
    void embeddingModelGenerates768Dimensions() {
        List<Float> vector = embeddingService.embed("Hello world");
        assertNotNull(vector);
        assertTrue(vector.size() > 0);
        System.out.println("Embedding dimensions: " + vector.size());
        assertEquals(768, vector.size());
    }

    @Test
    void embeddingDimensionReports768() {
        assertEquals(768, embeddingService.dimension());
    }
}
