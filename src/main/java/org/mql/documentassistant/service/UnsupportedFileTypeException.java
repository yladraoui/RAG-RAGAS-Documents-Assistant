package org.mql.documentassistant.service;

/**
 * Thrown when a file's type is not supported (only .pdf and .docx are allowed).
 * HTTP status 415 Unsupported Media Type.
 */
public class UnsupportedFileTypeException extends DocumentException {

    public UnsupportedFileTypeException(String message) {
        super(message, 415);
    }

    public UnsupportedFileTypeException(String message, Throwable cause) {
        super(message, 415, cause);
    }
}
