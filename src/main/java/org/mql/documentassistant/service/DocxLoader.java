package org.mql.documentassistant.service;

import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Word (.docx) document loader based on Apache POI.
 * Extracts paragraphs and tables in document order, preserving reading order.
 */
@Service
public class DocxLoader implements DocumentLoader {

    private static final String TYPE = "docx";

    @Override
    public boolean supports(String extension) {
        return TYPE.equalsIgnoreCase(extension);
    }

    @Override
    public LoadedDocument load(File file) throws DocumentImportException {
        if (file == null || !file.exists()) {
            throw new DocumentImportException(
                    "File not found: " + (file == null ? "null" : file.getPath()));
        }

        try (XWPFDocument document = new XWPFDocument(Files.newInputStream(file.toPath()))) {
            List<String> parts = new ArrayList<>();
            StringBuilder fullText = new StringBuilder();

            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    String text = paragraph.getText();
                    if (text != null && !text.isBlank()) {
                        parts.add(text);
                        fullText.append(text).append("\n");
                    }
                } else if (element instanceof XWPFTable table) {
                    StringBuilder tableText = new StringBuilder();
                    for (XWPFTableRow row : table.getRows()) {
                        List<String> cells = new ArrayList<>();
                        for (var cell : row.getTableCells()) {
                            cells.add(cell.getText());
                        }
                        tableText.append(String.join(" | ", cells)).append("\n");
                    }
                    String rendered = tableText.toString();
                    if (!rendered.isBlank()) {
                        parts.add(rendered);
                        fullText.append(rendered).append("\n");
                    }
                }
            }

            String text = fullText.toString();
            if (text == null || text.trim().isEmpty()) {
                throw new DocumentImportException(
                        "DOCX document contains no extractable text: " + file.getName());
            }

            // DOCX has no fixed page model; report a single pseudo-page so chunks
            // carry a page reference (page 1) while pageCount stays unknown (null).
            return new LoadedDocument(file.getName(), TYPE, null, text, List.of(text));
        } catch (DocumentImportException e) {
            throw e;
        } catch (Exception e) {
            throw new DocumentImportException(
                    "Failed to read DOCX file: " + file.getName() + " - " + e.getMessage(), e);
        }
    }
}
