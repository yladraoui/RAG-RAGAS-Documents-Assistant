package org.mql.documentassistant.service;

/**
 * A source reference cited programmatically from retrieved chunk metadata.
 */
public record SourceReference(
        String documentName,
        Integer pageNumber,
        Integer chunkIndex,
        String passage
) {
}
