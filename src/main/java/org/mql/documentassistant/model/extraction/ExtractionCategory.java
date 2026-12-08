package org.mql.documentassistant.model.extraction;

/**
 * Category of information to extract from the document.
 */
public enum ExtractionCategory {
    KEY_CONCEPTS("Key concepts and definitions"),
    TECHNOLOGIES("Technologies and tools mentioned"),
    IMPORTANT_DATES("Important dates"),
    MAIN_CONCLUSIONS("Main conclusions");

    private final String displayName;

    ExtractionCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
