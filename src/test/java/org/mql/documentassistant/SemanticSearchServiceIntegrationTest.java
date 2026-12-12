package org.mql.documentassistant;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mql.documentassistant.service.DocumentImportResult;
import org.mql.documentassistant.service.DocumentIngestionService;
import org.mql.documentassistant.service.DefaultDocumentLoaderRegistry;
import org.mql.documentassistant.service.DocumentValidator;
import org.mql.documentassistant.service.DefaultChunker;
import org.mql.documentassistant.service.PdfDocumentLoader;
import org.mql.documentassistant.service.SemanticSearchService;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.mql.documentassistant.config.AppConfig;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for semantic retrieval using local ONNX embeddings (all-MiniLM-L6-v2)
 * and Spring AI's SimpleVectorStore. Runs three different queries about the sample PDF
 * and displays retrieved passages with relevance scores and source metadata.
 */
@SpringBootTest(webEnvironment = org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE,
        classes = AppConfig.class)
class SemanticSearchServiceIntegrationTest {

    @TempDir
    Path tempDir;

    @Autowired
    private EmbeddingModel embeddingModel;

    @Autowired
    private SemanticSearchService semanticSearchService;

    private File createDemoPdf(String filename, String... pageTexts) throws IOException {
        File pdf = tempDir.resolve(filename).toFile();
        try (PDDocument document = new PDDocument()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    stream.newLineAtOffset(50, 700);
                    stream.showText(text);
                    stream.endText();
                }
            }
            document.save(pdf);
        }
        return pdf;
    }

    @Test
    void semanticSearchThreeQueries() throws IOException {
        File pdf = createDemoPdf("manual.pdf",
                "Chapter 1: Introduction to Artificial Intelligence. "
                        + "AI refers to systems that can perform tasks requiring human intelligence. "
                        + "Machine learning is a subset of AI that learns from data. ",
                "Chapter 2: Vector Stores and Embeddings. "
                        + "Embedding models convert text into numerical vectors. "
                        + "Vector stores index these vectors for fast similarity search. "
                        + "Cosine similarity measures the angle between vectors. ",
                "Chapter 3: Retrieval Augmented Generation. "
                        + "RAG combines retrieval with generation for grounded answers. "
                        + "Relevant document chunks are retrieved before asking the LLM. "
                        + "This reduces hallucinations and provides source citations. ");

        DocumentIngestionService documentService = new DocumentIngestionService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), new DefaultChunker(150, 20));
        DocumentImportResult result = documentService.importPdf(pdf);

        assertEquals("manual.pdf", result.getFilename());
        assertEquals(3, result.getPageCount());
        assertTrue(result.getChunkCount() > 0);

        // Index all chunks into the vector store
        semanticSearchService.indexDocuments(result.getChunks());

        System.out.println("=== Semantic Search Demo ===");
        System.out.println("Document: " + result.getFilename());
        System.out.println("Pages: " + result.getPageCount());
        System.out.println("Chunks indexed: " + result.getChunkCount());
        System.out.println();

        // Query 1: About AI
        List<SemanticSearchService.SearchResult> q1 = semanticSearchService.search("What is artificial intelligence?", 3);
        System.out.println("Query 1: What is artificial intelligence?");
        q1.forEach(r -> System.out.println(
                String.format("  score=%.4f page=%d chunk=%d file=%s | %s",
                        r.score(), r.pageNumber(), r.chunkIndex(), r.documentName(), r.content())));
        System.out.println();

        // Query 2: About embeddings
        List<SemanticSearchService.SearchResult> q2 = semanticSearchService.search("How do embeddings work?", 3);
        System.out.println("Query 2: How do embeddings work?");
        q2.forEach(r -> System.out.println(
                String.format("  score=%.4f page=%d chunk=%d file=%s | %s",
                        r.score(), r.pageNumber(), r.chunkIndex(), r.documentName(), r.content())));
        System.out.println();

        // Query 3: About RAG
        List<SemanticSearchService.SearchResult> q3 = semanticSearchService.search("What is RAG and how does it reduce hallucinations?", 3);
        System.out.println("Query 3: What is RAG and how does it reduce hallucinations?");
        q3.forEach(r -> System.out.println(
                String.format("  score=%.4f page=%d chunk=%d file=%s | %s",
                        r.score(), r.pageNumber(), r.chunkIndex(), r.documentName(), r.content())));

        // Assertions
        assertEquals(3, q1.size());
        assertEquals(3, q2.size());
        assertEquals(3, q3.size());

        // Each result should have valid metadata
        for (SemanticSearchService.SearchResult r : q1) {
            assertNotNull(r.content());
            assertNotNull(r.documentName());
            assertNotNull(r.pageNumber());
            assertNotNull(r.chunkIndex());
            assertNotNull(r.score());
            assertEquals("manual.pdf", r.documentName());
            assertTrue(r.pageNumber() >= 1 && r.pageNumber() <= 3);
        }

        // Query about AI should surface page 1 content prominently
        boolean aiOnPage1 = q1.stream()
                .anyMatch(r -> r.pageNumber() == 1 && r.content().toLowerCase().contains("artificial intelligence"));
        assertTrue(aiOnPage1, "AI query should retrieve page 1 content about artificial intelligence");

        // Query about RAG should surface page 3 content prominently
        boolean ragOnPage3 = q3.stream()
                .anyMatch(r -> r.pageNumber() == 3 && r.content().toLowerCase().contains("rag"));
        assertTrue(ragOnPage3, "RAG query should retrieve page 3 content about RAG");

        System.out.println();
        System.out.println("All assertions passed.");
    }

    @Test
    void embeddingModelProduces384Dimensions() {
        float[] embedding = embeddingModel.embed("test");
        assertEquals(384, embedding.length);
        System.out.println("Embedding dimension: " + embedding.length);
    }
}
