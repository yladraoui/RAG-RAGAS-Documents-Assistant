package org.mql.documentassistant.service;

/**
 * Thrown when a document contains no extractable text (e.g. a scanned/image-only
 * PDF). Extends {@link DocumentImportException} so existing catch blocks keep
 * working. HTTP status 422 Unprocessable Entity.
 */
public class EmptyDocumentException extends DocumentImportException {

    public EmptyDocumentException(String message) {
        super(message, 422);
    }

    public EmptyDocumentException(String message, Throwable cause) {
        super(message, 422, cause);
    }
}
