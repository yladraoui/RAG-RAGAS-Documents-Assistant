package org.mql.documentassistant.model.extraction;

/**
 * A key concept or definition extracted from the document, with a page reference.
 */
public record ConceptDto(
        String concept,
        String definition,
        Integer pageNumber
) {
}
