package org.mql.documentassistant.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    private static final String TEST_KEY = "gsk_testkey1234567890abcdef";
    private static final String TEST_MODEL = "llama-3.3-70b-versatile";

    @Test
    void sendPromptRetriesOn429ThenSucceeds() {
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(chatClient.prompt().user(ArgumentMatchers.anyString()).call().content())
                .thenThrow(new RuntimeException("429 rate limit"))
                .thenReturn("success answer");

        ChatService service = new ChatService(chatClient, TEST_KEY, TEST_MODEL);

        String result = service.sendPrompt("hello");

        assertEquals("success answer", result);
        verify(chatClient, times(3)).prompt();
    }

    @Test
    void sendPromptThrowsAfterMaxRetriesOnPersistent429() {
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(chatClient.prompt().user(ArgumentMatchers.anyString()).call().content())
                .thenThrow(new RuntimeException("429 rate limit"));

        ChatService service = new ChatService(chatClient, TEST_KEY, TEST_MODEL);

        assertThrows(RuntimeException.class, () -> service.sendPrompt("hello"));
        verify(chatClient, times(5)).prompt();
    }

    @Test
    void sendPromptDoesNotRetryOnNonRateLimitError() {
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(chatClient.prompt().user(ArgumentMatchers.anyString()).call().content())
                .thenThrow(new RuntimeException("connection refused"));

        ChatService service = new ChatService(chatClient, TEST_KEY, TEST_MODEL);

        assertThrows(RuntimeException.class, () -> service.sendPrompt("hello"));
        verify(chatClient, times(2)).prompt();
    }

    @Test
    void sendPromptSucceedsOnFirstAttempt() {
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(chatClient.prompt().user(ArgumentMatchers.anyString()).call().content())
                .thenReturn("first try answer");

        ChatService service = new ChatService(chatClient, TEST_KEY, TEST_MODEL);

        String result = service.sendPrompt("hello");

        assertEquals("first try answer", result);
        verify(chatClient, times(2)).prompt();
    }

    @Test
    void isRateLimitErrorDetects429() {
        ChatService service = new ChatService(mock(ChatClient.class), TEST_KEY, TEST_MODEL);

        assertTrue(reflectCallIsRateLimitError(service, new RuntimeException("HTTP 429: rate limit exceeded")));
        assertTrue(reflectCallIsRateLimitError(service, new RuntimeException("rate limit reached")));
        assertTrue(reflectCallIsRateLimitError(service, new RuntimeException("too many requests")));
        assertFalse(reflectCallIsRateLimitError(service, new RuntimeException("connection refused")));
        assertFalse(reflectCallIsRateLimitError(service, new RuntimeException("unauthorized 401")));
    }

    private boolean reflectCallIsRateLimitError(ChatService service, Exception e) {
        try {
            var method = ChatService.class.getDeclaredMethod("isRateLimitError", Exception.class);
            method.setAccessible(true);
            return (boolean) method.invoke(service, e);
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }
}
