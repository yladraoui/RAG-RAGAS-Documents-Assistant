package org.mql.documentassistant;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.mql.documentassistant.model.extraction.*;
import org.mql.documentassistant.service.ChatService;
import org.mql.documentassistant.service.DocumentImportResult;
import org.mql.documentassistant.service.DocumentIngestionService;
import org.mql.documentassistant.service.DefaultDocumentLoaderRegistry;
import org.mql.documentassistant.service.DocumentValidator;
import org.mql.documentassistant.service.DefaultChunker;
import org.mql.documentassistant.service.PdfDocumentLoader;
import org.mql.documentassistant.service.ExtractionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.mql.documentassistant.config.AppConfig;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for structured information extraction.
 * Tests all four extraction categories using a sample PDF.
 */
@SpringBootTest(webEnvironment = org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE,
        classes = AppConfig.class)
class ExtractionServiceIntegrationTest {

    @TempDir
    Path tempDir;

    @Autowired
    private ExtractionService extractionService;

    @Autowired
    private ChatService chatService;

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
    void extractKeyConcepts() throws IOException {
        chatService.setGroqApiKey(System.getenv("GROQ_API_KEY"));
        File pdf = createDemoPdf("concepts.pdf",
                "Machine learning is a subset of artificial intelligence that enables systems to learn from data. "
                        + "Deep learning uses neural networks with multiple layers to model complex patterns. "
                        + "Natural language processing allows computers to understand and generate human language. ");

        DocumentIngestionService documentService = new DocumentIngestionService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), new DefaultChunker(200, 30));
        DocumentImportResult result = documentService.importPdf(pdf);

        ExtractionResultDto extraction = extractionService.extract(result.getText(), ExtractionCategory.KEY_CONCEPTS);

        System.out.println("=== Key Concepts Extraction ===");
        System.out.println("Parsed successfully: " + extraction.parsedSuccessfully());
        System.out.println("Raw JSON: " + extraction.rawJson());
        extraction.concepts().forEach(c ->
                System.out.println("  Concept: " + c.concept() + " | Definition: " + c.definition() + " | Page: " + c.pageNumber()));

        assertNotNull(extraction);
        assertEquals(ExtractionCategory.KEY_CONCEPTS, extraction.category());
        // Verify parsed structure is valid
        assertNotNull(extraction.concepts());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GROQ_API_KEY", matches = ".+")
    void extractTechnologies() throws IOException {
        chatService.setGroqApiKey(System.getenv("GROQ_API_KEY"));
        File pdf = createDemoPdf("tech.pdf",
                "The system runs on Apache Kafka for event streaming and PostgreSQL for data storage. "
                        + "Python is used for data processing and TensorFlow for machine learning models. "
                        + "Docker containers are orchestrated using Kubernetes. ");

        DocumentIngestionService documentService = new DocumentIngestionService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), new DefaultChunker(200, 30));
        DocumentImportResult result = documentService.importPdf(pdf);

        ExtractionResultDto extraction = extractionService.extract(result.getText(), ExtractionCategory.TECHNOLOGIES);

        System.out.println("=== Technologies Extraction ===");
        System.out.println("Parsed successfully: " + extraction.parsedSuccessfully());
        System.out.println("Raw JSON: " + extraction.rawJson());
        extraction.technologies().forEach(t ->
                System.out.println("  Technology: " + t.technology() + " | Page: " + t.pageNumber()));

        assertNotNull(extraction);
        assertEquals(ExtractionCategory.TECHNOLOGIES, extraction.category());
        assertNotNull(extraction.technologies());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GROQ_API_KEY", matches = ".+")
    void extractImportantDates() throws IOException {
        chatService.setGroqApiKey(System.getenv("GROQ_API_KEY"));
        File pdf = createDemoPdf("dates.pdf",
                "The project was initiated on January 15, 2024. "
                        + "The first milestone was completed on March 30, 2024. "
                        + "The final release is scheduled for December 1, 2024. ");

        DocumentIngestionService documentService = new DocumentIngestionService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), new DefaultChunker(200, 30));
        DocumentImportResult result = documentService.importPdf(pdf);

        ExtractionResultDto extraction = extractionService.extract(result.getText(), ExtractionCategory.IMPORTANT_DATES);

        System.out.println("=== Important Dates Extraction ===");
        System.out.println("Parsed successfully: " + extraction.parsedSuccessfully());
        System.out.println("Raw JSON: " + extraction.rawJson());
        extraction.dates().forEach(d ->
                System.out.println("  Date: " + d.date() + " | Description: " + d.description() + " | Page: " + d.pageNumber()));

        assertNotNull(extraction);
        assertEquals(ExtractionCategory.IMPORTANT_DATES, extraction.category());
        assertNotNull(extraction.dates());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "GROQ_API_KEY", matches = ".+")
    void extractMainConclusions() throws IOException {
        chatService.setGroqApiKey(System.getenv("GROQ_API_KEY"));
        File pdf = createDemoPdf("conclusions.pdf",
                "The study found that remote work increases productivity by 15%. "
                        + "Employee satisfaction is higher with flexible work arrangements. "
                        + "Cost savings from reduced office space are significant. ");

        DocumentIngestionService documentService = new DocumentIngestionService(
                new DefaultDocumentLoaderRegistry(List.of(new PdfDocumentLoader())), new DocumentValidator(10485760, 5), new DefaultChunker(200, 30));
        DocumentImportResult result = documentService.importPdf(pdf);

        ExtractionResultDto extraction = extractionService.extract(result.getText(), ExtractionCategory.MAIN_CONCLUSIONS);

        System.out.println("=== Main Conclusions Extraction ===");
        System.out.println("Parsed successfully: " + extraction.parsedSuccessfully());
        System.out.println("Raw JSON: " + extraction.rawJson());
        extraction.conclusions().forEach(c ->
                System.out.println("  Conclusion: " + c.conclusion() + " | Page: " + c.pageNumber()));

        assertNotNull(extraction);
        assertEquals(ExtractionCategory.MAIN_CONCLUSIONS, extraction.category());
        assertNotNull(extraction.conclusions());
    }

    @Test
    void extractHandlesEmptyContent() {
        ExtractionResultDto extraction = extractionService.extract("", ExtractionCategory.KEY_CONCEPTS);

        assertFalse(extraction.parsedSuccessfully());
        assertNotNull(extraction.parseError());
        assertTrue(extraction.parseError().contains("empty"));
    }

    @Test
    void extractHandlesNullContent() {
        ExtractionResultDto extraction = extractionService.extract(null, ExtractionCategory.KEY_CONCEPTS);

        assertFalse(extraction.parsedSuccessfully());
        assertNotNull(extraction.parseError());
    }

    @Test
    void extractionResultContainsValidStructure() {
        // Verify all DTOs can be constructed with null page numbers (when LLM doesn't provide page refs)
        ConceptDto concept = new ConceptDto("AI", "Artificial Intelligence", null);
        assertNull(concept.pageNumber());
        assertEquals("AI", concept.concept());

        TechnologyDto tech = new TechnologyDto("Python", null);
        assertNull(tech.pageNumber());

        DateDto date = new DateDto("2024-01-01", "New Year", null);
        assertNull(date.pageNumber());

        ConclusionDto conclusion = new ConclusionDto("Remote work works", null);
        assertNull(conclusion.pageNumber());
    }
}
