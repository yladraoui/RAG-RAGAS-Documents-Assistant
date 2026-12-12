package org.mql.documentassistant.ui;

import org.mql.documentassistant.config.AppConfig;
import org.mql.documentassistant.service.ChatService;
import org.mql.documentassistant.service.DocumentIngestionService;
import org.mql.documentassistant.service.DocumentService;
import org.mql.documentassistant.service.RagService;
import org.mql.documentassistant.service.ExtractionService;
import org.mql.documentassistant.service.SemanticSearchService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * JavaFX application shell.
 * Bootstraps a plain Spring application context (no embedded web server)
 * and displays the main window with document, RAG chat, and extraction sections.
 */
public class DocumentAssistantApp extends Application {

    private ConfigurableApplicationContext springContext;

    @Override
    public void init() {
        springContext = new SpringApplicationBuilder(AppConfig.class)
                .web(WebApplicationType.NONE)
                .run();
    }

    @Override
    public void start(Stage primaryStage) {
        DocumentIngestionService ingestionService = springContext.getBean(DocumentIngestionService.class);
        DocumentService documentService = springContext.getBean(DocumentService.class);
        RagService ragService = springContext.getBean(RagService.class);
        ExtractionService extractionService = springContext.getBean(ExtractionService.class);
        SemanticSearchService semanticSearchService = springContext.getBean(SemanticSearchService.class);
        ChatService chatService = springContext.getBean(ChatService.class);

        MainView mainView = new MainView(ingestionService, documentService, ragService, extractionService, semanticSearchService, chatService);

        Scene scene = new Scene(mainView, 1000, 700);
        scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());

        primaryStage.setTitle("AI-Powered Document Assistant");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    @Override
    public void stop() {
        if (springContext != null) {
            springContext.close();
        }
    }
}
