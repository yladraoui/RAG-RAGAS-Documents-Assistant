package org.mql.documentassistant.service;

/**
 * Thrown when a file is malformed, unreadable, or its content does not match
 * its declared type. HTTP status 400 Bad Request.
 */
public class CorruptedFileException extends DocumentException {

    public CorruptedFileException(String message) {
        super(message, 400);
    }

    public CorruptedFileException(String message, Throwable cause) {
        super(message, 400, cause);
    }
}
