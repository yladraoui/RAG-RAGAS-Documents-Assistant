package org.mql.documentassistant.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/**
 * Validates document files before they are loaded and stored.
 *
 * <p>Checks the file extension AND the content type (magic bytes), enforces a
 * configurable maximum file size and a configurable maximum number of files per
 * upload. All checks produce typed exceptions carrying an HTTP-style status code
 * and a clean user-facing message.
 */
@Service
public class DocumentValidator {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx");

    private final long maxFileSize;
    private final int maxFiles;

    public DocumentValidator(
            @Value("${document.max-file-size:10485760}") long maxFileSize,
            @Value("${document.max-files:5}") int maxFiles) {
        this.maxFileSize = maxFileSize;
        this.maxFiles = maxFiles;
    }

    /**
     * Validates a single file: existence, allowed type, size, content match, non-empty.
     *
     * @param file the file to validate
     * @throws DocumentException one of the typed validation exceptions
     */
    public void validate(File file) {
        if (file == null) {
            throw new CorruptedFileException("File must not be null.");
        }
        if (!file.exists()) {
            throw new CorruptedFileException("File not found: " + file.getPath());
        }

        String extension = extensionOf(file).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new UnsupportedFileTypeException(
                    "Unsupported file type: ." + extension + ". Allowed types: .pdf, .docx");
        }

        long size = file.length();
        if (size == 0) {
            throw new EmptyDocumentException("File is empty: " + file.getName());
        }
        if (size > maxFileSize) {
            throw new FileTooLargeException(
                    "File too large: " + file.getName() + " (" + size + " bytes). Maximum: "
                            + maxFileSize + " bytes.");
        }

        String contentType = contentTypeOf(file);
        if (!contentTypeMatches(extension, contentType)) {
            throw new UnsupportedFileTypeException(
                    "File content does not match extension ." + extension
                            + " (detected content type: " + contentType + ").");
        }
    }

    /**
     * Validates a list of files: count limit, then each file individually.
     * One invalid file does not prevent reporting; the first error is thrown.
     *
     * @param files the files to validate
     * @throws DocumentException one of the typed validation exceptions
     */
    public void validate(List<File> files) {
        if (files == null || files.isEmpty()) {
            throw new CorruptedFileException("No files provided for upload.");
        }
        if (files.size() > maxFiles) {
            throw new FileTooLargeException(
                    "Too many files: " + files.size() + ". Maximum per upload: " + maxFiles + ".");
        }
        for (File file : files) {
            validate(file);
        }
    }

    public long getMaxFileSize() {
        return maxFileSize;
    }

    public int getMaxFiles() {
        return maxFiles;
    }

    private String extensionOf(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    private String contentTypeOf(File file) {
        try (InputStream is = Files.newInputStream(file.toPath())) {
            byte[] header = new byte[8];
            int read = is.read(header);
            if (read < 4) {
                return null;
            }
            if (header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F') {
                return "application/pdf";
            }
            if (header[0] == 'P' && header[1] == 'K' && header[2] == 0x3 && header[3] == 0x4) {
                return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    private boolean contentTypeMatches(String extension, String contentType) {
        if (contentType == null) {
            return false;
        }
        return switch (extension) {
            case "pdf" -> "application/pdf".equals(contentType);
            case "docx" -> contentType.contains("officedocument");
            default -> false;
        };
    }
}
