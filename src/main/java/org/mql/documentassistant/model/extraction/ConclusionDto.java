package org.mql.documentassistant.model.extraction;

/**
 * A main conclusion from the document, with a page reference.
 */
public record ConclusionDto(
        String conclusion,
        Integer pageNumber
) {
}
