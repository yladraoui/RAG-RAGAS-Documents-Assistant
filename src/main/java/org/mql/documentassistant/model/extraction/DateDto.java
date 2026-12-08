package org.mql.documentassistant.model.extraction;

/**
 * An important date mentioned in the document, with description and page reference.
 */
public record DateDto(
        String date,
        String description,
        Integer pageNumber
) {
}
