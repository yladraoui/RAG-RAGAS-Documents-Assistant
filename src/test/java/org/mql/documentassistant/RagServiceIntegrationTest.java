package org.mql.documentassistant;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.mql.documentassistant.model.DocumentChunk;
import org.mql.documentassistant.service.ChatService;
import org.mql.documentassistant.service.DocumentImportResult;
import org.mql.documentassistant.service.DocumentIngestionService;
import org.mql.documentassistant.service.DefaultDocumentLoaderRegistry;
import org.mql.documentassistant.service.DocumentValidator;
import org.mql.documentassistant.service.DefaultChunker;
import org.mql.documentassistant.service.PdfDocumentLoader;
import org.mql.documentassistant.service.RagResponse;
import org.mql.documentassistant.service.RagService;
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
 * Integration test for the complete RAG pipeline.
 * Creates a sample PDF, indexes it, and asks real questions,
 * verifying that answers are grounded with programmatic citations.
 */
@SpringBootTest(webEnvironment = org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE,
        classes = AppConfig.class)
class RagServiceIntegrationTest {

    @TempDir
    Path tempDir;

    @Autowired
    private RagService ragService;

    @Autowired
    private ChatService chatService;

    @Autowired
    private SemanticSearchService semanticSearchService;

    @Autowired
    private EmbeddingModel embeddingModel;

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
    @EnabledIfEnvironmentVariable(named = "GROQ_API_KEY", matches = ".+")
    void ragAnswersGroundedQuestionsWithCitations() throws IOException {
        chatService.setGroqApiKey(System.getenv("GROQ_API_KEY"));
        File pdf = createDemoPdf("handbook.pdf",
                "Employee Onboarding Guide. "
                        + "New employees must complete orientation on their first day. "
                        + "Orientation covers company policies, safety procedures, and IT setup. "
                        + "The HR department schedules orientation sessions every Monday at 9 AM. ",
                "Remote Work Policy. "
                        + "Employees may work remotely up to two days per week with manager approval. "
                        + "Remote work requests must be submitted through the HR portal at least one week in advance. "
                        + "All remote employees must attend the weekly team meeting on Wednesdays. ",
                "Expense Reimbursement. "
                        + "Business travel expenses are reimbursed within 30 days of submission. "
                        + "Receipts are required for all expenses over $25. "
                        + "Mileage is reimbursed at $0.58 per mile. "
                        + "Expense reports must be approved by the department manager before payment. ");

        // Extract, chunk, and index
        DocumentIngestionService documentService = new DocumentIngestionService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), new DefaultChunker(200, 30));
        DocumentImportResult result = documentService.importPdf(pdf);
        assertEquals(3, result.getPageCount());
        assertTrue(result.getChunkCount() > 0);

        semanticSearchService.indexDocuments(result.getChunks());

        System.out.println("=== RAG Pipeline Demo ===");
        System.out.println("Document: " + result.getFilename());
        System.out.println("Pages: " + result.getPageCount());
        System.out.println("Chunks: " + result.getChunkCount());
        System.out.println();

        // Question 1: About onboarding
        RagResponse r1 = ragService.answer("When does new employee orientation take place?");
        System.out.println("Q1: When does new employee orientation take place?");
        System.out.println("A1: " + r1.answer());
        System.out.println("Sources: " + r1.sources());
        System.out.println();

        // Question 2: About remote work
        RagResponse r2 = ragService.answer("How many days per week can employees work remotely?");
        System.out.println("Q2: How many days per week can employees work remotely?");
        System.out.println("A2: " + r2.answer());
        System.out.println("Sources: " + r2.sources());
        System.out.println();

        // Question 3: About expenses
        RagResponse r3 = ragService.answer("What is the mileage reimbursement rate?");
        System.out.println("Q3: What is the mileage reimbursement rate?");
        System.out.println("A3: " + r3.answer());
        System.out.println("Sources: " + r3.sources());
        System.out.println();

        // Assertions - answers should be grounded
        assertNotNull(r1.answer());
        assertFalse(r1.answer().isBlank());
        assertFalse(r1.sources().isEmpty());
        assertTrue(r1.sources().get(0).pageNumber() == 1, "Onboarding answer should cite page 1");

        assertNotNull(r2.answer());
        assertFalse(r2.sources().isEmpty());

        assertNotNull(r3.answer());
        assertFalse(r3.sources().isEmpty());

        // Verify source metadata is present and valid
        for (RagResponse r : List.of(r1, r2, r3)) {
            for (var src : r.sources()) {
                assertNotNull(src.documentName());
                assertNotNull(src.pageNumber());
                assertNotNull(src.passage());
                assertEquals("handbook.pdf", src.documentName());
                assertTrue(src.pageNumber() >= 1 && src.pageNumber() <= 3);
            }
        }

        System.out.println("All RAG assertions passed.");
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GROQ_API_KEY", matches = ".+")
    void ragStatesInsufficientInformation() throws IOException {
        chatService.setGroqApiKey(System.getenv("GROQ_API_KEY"));
        File pdf = createDemoPdf("limited.pdf",
                "The company was founded in 2010. "
                        + "It specializes in software development. ");

        DocumentIngestionService documentService = new DocumentIngestionService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), new DefaultChunker(200, 30));
        DocumentImportResult result = documentService.importPdf(pdf);
        semanticSearchService.indexDocuments(result.getChunks());

        // Ask about something not in the document
        RagResponse response = ragService.answer("What is the company's stock price?");

        System.out.println("Q: What is the company's stock price?");
        System.out.println("A: " + response.answer());

        // Should state that information is unavailable
        String lower = response.answer().toLowerCase();
        assertTrue(
                lower.contains("no mention") ||
                lower.contains("does not mention") ||
                lower.contains("not mentioned") ||
                lower.contains("not in the") ||
                lower.contains("cannot") ||
                lower.contains("unavailable") ||
                lower.contains("insufficient") ||
                lower.contains("do not have") ||
                lower.contains("does not contain") ||
                lower.contains("not available"),
                "Response should indicate insufficient information: " + response.answer());
    }

    @Test
    void ragRejectsEmptyQuestion() {
        assertThrows(IllegalArgumentException.class, () -> ragService.answer(""));
        assertThrows(IllegalArgumentException.class, () -> ragService.answer("   "));
        assertThrows(IllegalArgumentException.class, () -> ragService.answer(null));
    }

    @Test
    void toPlainTextStripsMarkdownFormatting() {
        String markdown = """
                ### Summary
                The **employee onboarding** takes place every *Monday* at `9 AM`.
                * Bring your [ID badge](https://example.com/id)
                * Review `my_policy_doc`

                | Day | Activity |
                | --- | --- |
                | Mon | Orientation |
                """;
        String plain = ragService.toPlainText(markdown);

        assertFalse(plain.contains("**"));
        assertFalse(plain.contains("###"));
        assertFalse(plain.contains("`"));
        assertFalse(plain.contains("[ID badge]("));
        assertTrue(plain.contains("Summary"));
        assertTrue(plain.contains("The employee onboarding takes place every Monday at 9 AM."));
        assertTrue(plain.contains("- Bring your ID badge"));
        assertTrue(plain.contains("- Review my_policy_doc"));
    }
}
