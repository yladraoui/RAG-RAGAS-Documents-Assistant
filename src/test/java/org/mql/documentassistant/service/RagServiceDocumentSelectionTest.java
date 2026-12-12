package org.mql.documentassistant.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mql.documentassistant.service.SemanticSearchService.SearchResult;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RagServiceDocumentSelectionTest {

    @Mock
    private ChatService chatService;

    @Mock
    private Retriever retriever;

    private RagService service(boolean apiKey) {
        RagService service = new RagService(chatService, retriever);
        when(chatService.hasApiKey()).thenReturn(apiKey);
        return service;
    }

    @Test
    void selectDocumentsScopesRetrieval() {
        RagService service = service(true);
        UUID doc1 = UUID.randomUUID();
        UUID doc2 = UUID.randomUUID();

        service.selectDocuments(Set.of(doc1, doc2));

        when(chatService.sendPrompt(anyString())).thenReturn("answer");
        when(retriever.retrieve(eq("q"), eq(3), eq(4000), eq(Set.of(doc1, doc2))))
                .thenReturn(List.of());

        service.answer("q");

        verify(retriever).retrieve(eq("q"), eq(3), eq(4000), eq(Set.of(doc1, doc2)));
    }

    @Test
    void selectAllDocumentsSearchesAll() {
        RagService service = service(true);
        service.selectDocuments(Set.of(UUID.randomUUID()));
        service.selectAllDocuments();

        when(chatService.sendPrompt(anyString())).thenReturn("answer");
        when(retriever.retrieve(eq("q"), eq(3), eq(4000), isNull()))
                .thenReturn(List.of());

        service.answer("q");

        verify(retriever).retrieve(eq("q"), eq(3), eq(4000), isNull());
    }

    @Test
    void getSelectedDocumentIdsReturnsCopy() {
        RagService service = service(true);
        UUID doc1 = UUID.randomUUID();
        UUID doc2 = UUID.randomUUID();

        service.selectDocuments(Set.of(doc1, doc2));

        Set<UUID> ids = service.getSelectedDocumentIds();
        assertEquals(2, ids.size());
        assertTrue(ids.contains(doc1));
        assertTrue(ids.contains(doc2));

        // Returned set is a copy: modifying internal selection doesn't affect it
        service.selectDocuments(Set.of(doc1));
        assertEquals(1, service.getSelectedDocumentIds().size());
        assertTrue(service.getSelectedDocumentIds().contains(doc1));
        assertFalse(service.getSelectedDocumentIds().contains(doc2));
    }

    @Test
    void noSelectionMeansAllDocuments() {
        RagService service = service(true);
        assertTrue(service.getSelectedDocumentIds().isEmpty());

        when(chatService.sendPrompt(anyString())).thenReturn("answer");
        when(retriever.retrieve(eq("q"), eq(3), eq(4000), isNull()))
                .thenReturn(List.of());

        service.answer("q");

        verify(retriever).retrieve(eq("q"), eq(3), eq(4000), isNull());
    }

    @Test
    void emptySelectionMeansAllDocuments() {
        RagService service = service(true);
        service.selectDocuments(Set.of());

        when(chatService.sendPrompt(anyString())).thenReturn("answer");
        when(retriever.retrieve(eq("q"), eq(3), eq(4000), isNull()))
                .thenReturn(List.of());

        service.answer("q");

        verify(retriever).retrieve(eq("q"), eq(3), eq(4000), isNull());
    }
}
