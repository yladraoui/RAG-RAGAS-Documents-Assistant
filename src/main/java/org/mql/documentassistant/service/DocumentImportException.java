package org.mql.documentassistant.service;

/**
 * Exception thrown when a PDF document cannot be imported or processed.
 */
public class DocumentImportException extends RuntimeException {

    public DocumentImportException(String message) {
        super(message);
    }

    public DocumentImportException(String message, Throwable cause) {
        super(message, cause);
    }
}
