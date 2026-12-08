package org.mql.documentassistant.model.extraction;

/**
 * A technology or tool mentioned in the document, with a page reference.
 */
public record TechnologyDto(
        String technology,
        Integer pageNumber
) {
}
