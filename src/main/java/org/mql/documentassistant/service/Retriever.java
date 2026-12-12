package org.mql.documentassistant.service;

import org.mql.documentassistant.service.SemanticSearchService.SearchResult;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Abstraction over document retrieval. Returns the top-K most relevant
 * chunks for a query, constrained by a maximum context size (character
 * budget) so that prompts stay within the Groq model's context limits.
 *
 * <p>Business code depends on this interface, never on a concrete retrieval
 * implementation, allowing different scoring strategies (semantic, keyword,
 * BM25) to be swapped in without changing callers.
 */
public interface Retriever {

    /**
     * Retrieves the most relevant chunks for the given query.
     *
     * @param query           the natural-language query
     * @param topK            maximum number of chunks to consider
     * @param maxContextChars maximum total characters of returned chunk content
     * @return a list of search results, ordered by relevance, within the char budget
     */
    List<SearchResult> retrieve(String query, int topK, int maxContextChars);

    /**
     * Retrieves the most relevant chunks for the given query, optionally
     * restricted to a set of document ids. When {@code documentIds} is null or
     * empty, all indexed documents are searched.
     *
     * @param query           the natural-language query
     * @param topK            maximum number of chunks to consider
     * @param maxContextChars maximum total characters of returned chunk content
     * @param documentIds     optional set of document ids to restrict the search to
     * @return a list of search results, ordered by relevance, within the char budget
     */
    List<SearchResult> retrieve(String query, int topK, int maxContextChars, Set<UUID> documentIds);
}
