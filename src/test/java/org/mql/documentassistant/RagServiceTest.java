package org.mql.documentassistant.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mql.documentassistant.service.SemanticSearchService.SearchResult;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RagServiceTest {

    @Mock
    private ChatService chatService;

    @Mock
    private Retriever retriever;

    private SearchResult result(String doc, Integer page, Integer chunk, String content, UUID docId) {
        return new SearchResult(content, doc, page, chunk, docId, 0.9);
    }

    private RagService service(boolean apiKey) {
        RagService service = new RagService(chatService, retriever);
        when(chatService.hasApiKey()).thenReturn(apiKey);
        return service;
    }

    @Test
    void answerReturnsSourcesWithFilenameAndPage() {
        RagService service = service(true);
        SearchResult r = result("report.pdf", 3, 2, "Quarterly revenue grew 20%.", UUID.randomUUID());
        when(retriever.retrieve(anyString(), eq(3), eq(4000), isNull())).thenReturn(List.of(r));
        when(chatService.sendPrompt(anyString())).thenReturn("Revenue grew 20%.");

        RagResponse response = service.answer("What was the revenue growth?");

        assertEquals("Revenue grew 20%.", response.answer());
        assertEquals(1, response.sources().size());
        SourceReference src = response.sources().get(0);
        assertEquals("report.pdf", src.documentName());
        assertEquals(Integer.valueOf(3), src.pageNumber());
        assertEquals(Integer.valueOf(2), src.chunkIndex());
        assertEquals("Quarterly revenue grew 20%.", src.passage());
        assertNotNull(response.context());
        assertTrue(response.context().contains("report.pdf"));
        assertTrue(response.context().contains("page 3"));
    }

    @Test
    void answerReturnsMultipleSources() {
        RagService service = service(true);
        SearchResult r1 = result("doc1.pdf", 1, 0, "First chunk content.", UUID.randomUUID());
        SearchResult r2 = result("doc2.pdf", 2, 1, "Second chunk content.", UUID.randomUUID());
        when(retriever.retrieve(eq("query"), eq(3), eq(4000), isNull())).thenReturn(List.of(r1, r2));
        when(chatService.sendPrompt(anyString())).thenReturn("Combined answer.");

        RagResponse response = service.answer("query");

        assertEquals(2, response.sources().size());
        assertEquals("doc1.pdf", response.sources().get(0).documentName());
        assertEquals("doc2.pdf", response.sources().get(1).documentName());
        assertEquals(Integer.valueOf(1), response.sources().get(0).pageNumber());
        assertEquals(Integer.valueOf(2), response.sources().get(1).pageNumber());
    }

    @Test
    void answerReturnsEmptySourcesWhenNoResults() {
        RagService service = service(true);
        when(retriever.retrieve(eq("anything"), eq(3), eq(4000), isNull())).thenReturn(List.of());

        RagResponse response = service.answer("anything");

        assertTrue(response.sources().isEmpty());
        assertTrue(response.context().isEmpty());
        assertTrue(response.answer().contains("could not find any relevant information"));
    }

    @Test
    void answerThrowsWhenQuestionEmpty() {
        RagService service = service(true);
        assertThrows(IllegalArgumentException.class, () -> service.answer(""));
        assertThrows(IllegalArgumentException.class, () -> service.answer("   "));
        assertThrows(IllegalArgumentException.class, () -> service.answer(null));
    }

    @Test
    void answerThrowsWhenNoApiKey() {
        RagService service = service(false);
        when(retriever.retrieve(eq("q"), eq(3), eq(4000), isNull())).thenReturn(List.of());
        assertThrows(IllegalStateException.class, () -> service.answer("q"));
    }

    @Test
    void answerUsesFallbackWhenModelReturnsEmpty() {
        RagService service = service(true);
        SearchResult r = result("doc.pdf", 1, 0, "content", UUID.randomUUID());
        when(retriever.retrieve(eq("q"), eq(3), eq(4000), isNull())).thenReturn(List.of(r));
        when(chatService.sendPrompt(anyString())).thenReturn("   ");

        RagResponse response = service.answer("q");

        assertTrue(response.answer().contains("could not generate an answer"));
    }

    @Test
    void toPlainTextStripsMarkdownCitationFormatting() {
        RagService service = service(true);
        String markdown = "The answer is **bold** and `code` here.\n\n[link](http://example.com)";
        String plain = service.toPlainText(markdown);

        assertFalse(plain.contains("**"));
        assertFalse(plain.contains("`"));
        assertFalse(plain.contains("]("));
        assertTrue(plain.contains("The answer is bold and code here."));
        assertTrue(plain.contains("link"));
    }

    @Test
    void generateAnswerIncludesSourceMetadataInContext() {
        RagService service = service(true);
        SearchResult r = result("manual.pdf", 5, 0, "Install the software first.", UUID.randomUUID());
        when(retriever.retrieve(eq("install"), eq(3), eq(4000), isNull())).thenReturn(List.of(r));
        when(chatService.sendPrompt(anyString())).thenReturn("Install first.");

        RagResponse response = service.answer("install");

        assertTrue(response.context().contains("Source: manual.pdf"));
        assertTrue(response.context().contains("page 5"));
        assertTrue(response.context().contains("Install the software first."));
    }

    @Test
    void contextsMatchRetrievedChunks() {
        RagService service = service(true);
        UUID docId = UUID.randomUUID();
        SearchResult r1 = result("doc.pdf", 1, 0, "First chunk text.", docId);
        SearchResult r2 = result("doc.pdf", 2, 1, "Second chunk text.", docId);
        when(retriever.retrieve(eq("query"), eq(3), eq(4000), isNull()))
                .thenReturn(List.of(r1, r2));
        when(chatService.sendPrompt(anyString())).thenReturn("answer");

        RagResponse response = service.answer("query");

        assertEquals(2, response.contexts().size());
        assertEquals("First chunk text.", response.contexts().get(0));
        assertEquals("Second chunk text.", response.contexts().get(1));
    }

    @Test
    void contextsEmptyWhenNoResults() {
        RagService service = service(true);
        when(retriever.retrieve(eq("anything"), eq(3), eq(4000), isNull()))
                .thenReturn(List.of());

        RagResponse response = service.answer("anything");

        assertTrue(response.contexts().isEmpty());
    }
}
