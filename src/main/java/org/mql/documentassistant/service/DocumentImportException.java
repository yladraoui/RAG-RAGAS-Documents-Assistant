package org.mql.documentassistant.service;

/**
 * Thrown when a document cannot be imported or processed (default status 400).
 * Kept as a direct subclass of {@link DocumentException} so existing callers
 * that catch {@link DocumentImportException} continue to work.
 */
public class DocumentImportException extends DocumentException {

    public DocumentImportException(String message) {
        super(message, 400);
    }

    public DocumentImportException(String message, Throwable cause) {
        super(message, 400, cause);
    }

    protected DocumentImportException(String message, int statusCode) {
        super(message, statusCode);
    }

    protected DocumentImportException(String message, int statusCode, Throwable cause) {
        super(message, statusCode, cause);
    }
}
