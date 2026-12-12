package org.mql.documentassistant.service;

import org.mql.documentassistant.model.DocumentChunk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Default {@link Chunker}: character-based overlapping chunking that tries to
 * split on sentence/paragraph boundaries when possible.
 */
@Service
public class DefaultChunker implements Chunker {

    private static final Pattern SENTENCE_BOUNDARY = Pattern.compile("(?<=[.!?])\\s+");

    private final int chunkSize;
    private final int chunkOverlap;

    public DefaultChunker(
            @Value("${document.chunk-size:1000}") int chunkSize,
            @Value("${document.chunk-overlap:150}") int chunkOverlap) {
        this.chunkSize = Math.max(1, chunkSize);
        this.chunkOverlap = Math.max(0, Math.min(chunkOverlap, this.chunkSize - 1));
    }

    @Override
    public List<DocumentChunk> chunk(String text, String filename, Integer pageNumber) {
        List<DocumentChunk> chunks = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return chunks;
        }

        int start = 0;
        int textLength = text.length();
        int chunkIndex = 0;
        while (start < textLength) {
            int end = boundaryEnd(text, start, chunkSize, textLength);
            String chunkText = text.substring(start, end).trim();
            if (!chunkText.isEmpty()) {
                chunks.add(new DocumentChunk(null, chunkText, filename, pageNumber, chunkIndex));
                chunkIndex++;
            }
            if (end >= textLength) {
                break;
            }
            start = end - chunkOverlap;
            if (start < 0) {
                start = 0;
            }
        }
        return chunks;
    }

    private int boundaryEnd(String text, int start, int chunkSize, int textLength) {
        int hardEnd = Math.min(start + chunkSize, textLength);
        if (hardEnd >= textLength) {
            return textLength;
        }
        // Prefer to end at a sentence boundary within the last quarter of the chunk.
        int searchFrom = Math.max(start, hardEnd - chunkSize / 4);
        java.util.regex.Matcher m = SENTENCE_BOUNDARY.matcher(text);
        int best = hardEnd;
        m.region(searchFrom, hardEnd);
        while (m.find()) {
            int boundary = m.end();
            if (boundary <= hardEnd) {
                best = boundary;
            }
        }
        return best > start ? best : hardEnd;
    }

    public int getChunkSize() {
        return chunkSize;
    }

    public int getChunkOverlap() {
        return chunkOverlap;
    }
}
