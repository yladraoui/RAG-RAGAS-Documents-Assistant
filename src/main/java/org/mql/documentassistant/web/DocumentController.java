package org.mql.documentassistant.web;

import org.mql.documentassistant.model.Document;
import org.mql.documentassistant.model.DocumentChunk;
import org.mql.documentassistant.service.DocumentException;
import org.mql.documentassistant.service.DocumentImportResult;
import org.mql.documentassistant.service.DocumentIngestionService;
import org.mql.documentassistant.service.DocumentService;
import org.mql.documentassistant.service.SemanticSearchService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * REST controller for document import.
 * Endpoint: POST /api/documents/import (multipart files)
 */
@RestController
public class DocumentController {

    private final DocumentIngestionService ingestionService;
    private final DocumentService documentService;
    private final SemanticSearchService semanticSearchService;

    public DocumentController(DocumentIngestionService ingestionService,
                              DocumentService documentService,
                              SemanticSearchService semanticSearchService) {
        this.ingestionService = ingestionService;
        this.documentService = documentService;
        this.semanticSearchService = semanticSearchService;
    }

    /**
     * Import one or more documents (PDF or DOCX). Each file is validated and
     * indexed independently; one bad file does not block the others.
     *
     * @param files the uploaded files
     * @return per-file import results
     */
    @PostMapping("/api/documents/import")
    public Map<String, Object> importDocuments(@RequestParam("files") MultipartFile[] files) {
        if (files == null || files.length == 0) {
            return Map.of("results", List.of());
        }

        List<Map<String, Object>> results = new ArrayList<>();
        for (MultipartFile file : files) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("filename", file.getOriginalFilename());
            try {
                File tempFile = toTempFile(file);
                DocumentImportResult importResult = ingestionService.importDocument(tempFile);
                Document document = Document.fromLoaded(
                        importResult.getFilename(),
                        importResult.getFilename().toLowerCase().endsWith(".docx") ? "docx" : "pdf",
                        importResult.getPageCount(),
                        importResult.getText());
                document = documentService.add(document);
                UUID documentId = document.id();
                List<DocumentChunk> chunksWithId = importResult.getChunks().stream()
                        .map(c -> c.assignedTo(documentId))
                        .collect(Collectors.toList());
                documentService.storeChunks(documentId, chunksWithId);
                semanticSearchService.indexDocuments(chunksWithId);

                result.put("status", "ok");
                result.put("documentId", documentId.toString());
                result.put("pageCount", importResult.getPageCount());
                result.put("chunkCount", importResult.getChunkCount());
                result.put("error", null);
            } catch (DocumentException e) {
                result.put("status", "error");
                result.put("documentId", null);
                result.put("pageCount", 0);
                result.put("chunkCount", 0);
                result.put("error", Map.of("code", e.getStatusCode(), "message", e.getUserMessage()));
            } catch (Exception e) {
                result.put("status", "error");
                result.put("documentId", null);
                result.put("pageCount", 0);
                result.put("chunkCount", 0);
                result.put("error", Map.of("code", 500, "message", e.getMessage()));
            }
            results.add(result);
        }
        return Map.of("results", results);
    }

    @ExceptionHandler(DocumentException.class)
    public ResponseEntity<Map<String, Object>> handleDocumentException(DocumentException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(Map.of("error", Map.of("code", e.getStatusCode(), "message", e.getUserMessage())));
    }

    private File toTempFile(MultipartFile file) throws IOException {
        File temp = File.createTempFile("upload-", null);
        try {
            Files.copy(file.getInputStream(), temp.toPath());
        } finally {
            temp.deleteOnExit();
        }
        return temp;
    }
}
