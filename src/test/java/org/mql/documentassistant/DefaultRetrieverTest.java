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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DefaultRetrieverTest {

    @Mock
    private SemanticSearchService semanticSearchService;

    private DefaultRetriever newRetriever() {
        return new DefaultRetriever(semanticSearchService);
    }

    @Test
    void retrieveReturnsResultsWithinCharBudget() {
        SearchResult r1 = new SearchResult("short chunk", "doc1.pdf", 1, 0, null, 0.9);
        SearchResult r2 = new SearchResult("this is a longer chunk that takes more space", "doc1.pdf", 1, 1, null, 0.8);

        when(semanticSearchService.search(eq("query"), eq(5), isNull())).thenReturn(List.of(r1, r2));

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 5, 50);

        assertEquals(1, results.size());
        assertEquals("short chunk", results.get(0).content());
    }

    @Test
    void retrieveIncludesFirstChunkEvenIfItExceedsBudget() {
        SearchResult r1 = new SearchResult("this is a very long chunk that exceeds the entire budget on its own",
                "doc1.pdf", 1, 0, null, 0.9);

        when(semanticSearchService.search(eq("query"), eq(5), isNull())).thenReturn(List.of(r1));

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 5, 10);

        assertEquals(1, results.size());
        assertEquals("this is a very long chunk that exceeds the entire budget on its own", results.get(0).content());
    }

    @Test
    void retrieveReturnsEmptyWhenNoResults() {
        when(semanticSearchService.search(eq("query"), eq(5), isNull())).thenReturn(List.of());

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 5, 1000);

        assertTrue(results.isEmpty());
    }

    @Test
    void retrieveRespectsTopKLimit() {
        SearchResult r1 = new SearchResult("chunk one", "doc1.pdf", 1, 0, null, 0.9);
        SearchResult r2 = new SearchResult("chunk two", "doc1.pdf", 1, 1, null, 0.8);
        SearchResult r3 = new SearchResult("chunk three", "doc1.pdf", 1, 2, null, 0.7);

        when(semanticSearchService.search(eq("query"), eq(2), isNull())).thenReturn(List.of(r1, r2));

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 2, 1000);

        assertEquals(2, results.size());
        verify(semanticSearchService).search(eq("query"), eq(2), isNull());
    }

    @Test
    void retrieveHandlesEmptyQuery() {
        DefaultRetriever retriever = newRetriever();
        assertTrue(retriever.retrieve("", 5, 1000).isEmpty());
        assertTrue(retriever.retrieve("   ", 5, 1000).isEmpty());
        assertTrue(retriever.retrieve(null, 5, 1000).isEmpty());
    }

    @Test
    void retrieveHandlesInvalidParameters() {
        DefaultRetriever retriever = newRetriever();
        assertTrue(retriever.retrieve("query", 0, 1000).isEmpty());
        assertTrue(retriever.retrieve("query", -1, 1000).isEmpty());
        assertTrue(retriever.retrieve("query", 5, 0).isEmpty());
        assertTrue(retriever.retrieve("query", 5, -1).isEmpty());
    }

    @Test
    void retrieveCombinesMultipleChunksWithinBudget() {
        SearchResult r1 = new SearchResult("alpha beta gamma", "doc1.pdf", 1, 0, null, 0.9);
        SearchResult r2 = new SearchResult("delta epsilon zeta", "doc2.pdf", 2, 1, null, 0.8);
        SearchResult r3 = new SearchResult("eta theta iota kappa lambda", "doc3.pdf", 3, 2, null, 0.7);

        when(semanticSearchService.search(eq("query"), eq(5), isNull())).thenReturn(List.of(r1, r2, r3));

        DefaultRetriever retriever = newRetriever();
        // "alpha beta gamma" = 16, "delta epsilon zeta" = 19, total = 35
        // "eta theta iota kappa lambda" = 29, would make 64 > 50, so excluded
        List<SearchResult> results = retriever.retrieve("query", 5, 50);

        assertEquals(2, results.size());
        assertEquals("alpha beta gamma", results.get(0).content());
        assertEquals("delta epsilon zeta", results.get(1).content());
    }

    @Test
    void retrievePreservesDocumentMetadata() {
        UUID docId = UUID.randomUUID();
        SearchResult r1 = new SearchResult("content", "report.pdf", 3, 2, docId, 0.95);

        when(semanticSearchService.search(eq("query"), eq(5), isNull())).thenReturn(List.of(r1));

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 5, 1000);

        assertEquals(1, results.size());
        SearchResult result = results.get(0);
        assertEquals("report.pdf", result.documentName());
        assertEquals(Integer.valueOf(3), result.pageNumber());
        assertEquals(Integer.valueOf(2), result.chunkIndex());
        assertEquals(docId, result.documentId());
        assertEquals(0.95, result.score());
    }

    @Test
    void retrieveFiltersByDocumentIds() {
        UUID doc1 = UUID.randomUUID();
        UUID doc2 = UUID.randomUUID();
        SearchResult r1 = new SearchResult("chunk from doc1", "doc1.pdf", 1, 0, doc1, 0.9);
        SearchResult r2 = new SearchResult("chunk from doc2", "doc2.pdf", 1, 0, doc2, 0.8);

        when(semanticSearchService.search("query", 5, Set.of(doc1)))
                .thenReturn(List.of(r1));

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 5, 1000, Set.of(doc1));

        assertEquals(1, results.size());
        assertEquals(doc1, results.get(0).documentId());
        verify(semanticSearchService).search("query", 5, Set.of(doc1));
    }

    @Test
    void retrieveWithNullDocumentIdsSearchesAll() {
        SearchResult r1 = new SearchResult("chunk", "doc1.pdf", 1, 0, null, 0.9);
        when(semanticSearchService.search("query", 5, null))
                .thenReturn(List.of(r1));

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 5, 1000, null);

        assertEquals(1, results.size());
        verify(semanticSearchService).search("query", 5, null);
    }

    @Test
    void retrieveWithEmptyDocumentIdsSearchesAll() {
        SearchResult r1 = new SearchResult("chunk", "doc1.pdf", 1, 0, null, 0.9);
        when(semanticSearchService.search("query", 5, Set.of()))
                .thenReturn(List.of(r1));

        DefaultRetriever retriever = newRetriever();
        List<SearchResult> results = retriever.retrieve("query", 5, 1000, Set.of());

        assertEquals(1, results.size());
        verify(semanticSearchService).search("query", 5, Set.of());
    }
}
