package org.mql.documentassistant.service;

/**
 * Thrown when a file exceeds the configured maximum size.
 * HTTP status 413 Payload Too Large.
 */
public class FileTooLargeException extends DocumentException {

    public FileTooLargeException(String message) {
        super(message, 413);
    }

    public FileTooLargeException(String message, Throwable cause) {
        super(message, 413, cause);
    }
}
