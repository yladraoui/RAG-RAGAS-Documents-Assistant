package org.mql.documentassistant.service;

/**
 * Base exception for document import/validation errors.
 * Carries an HTTP-style status code and a user-facing message so callers
 * (UI, endpoint, handler) can present a clean error without exposing internals.
 */
public class DocumentException extends RuntimeException {

    private final int statusCode;

    public DocumentException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public DocumentException(String message, int statusCode, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    /**
     * HTTP-style status code (e.g. 400, 413, 415, 422).
     */
    public int getStatusCode() {
        return statusCode;
    }

    /**
     * Clean, user-facing message suitable for display.
     */
    public String getUserMessage() {
        return getMessage();
    }
}
