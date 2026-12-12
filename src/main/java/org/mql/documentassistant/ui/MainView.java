package org.mql.documentassistant.ui;

import org.mql.documentassistant.model.Document;
import org.mql.documentassistant.model.DocumentChunk;
import org.mql.documentassistant.model.extraction.*;
import org.mql.documentassistant.service.*;
import org.mql.documentassistant.service.SourceReference;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Main desktop view with three functional sections:
 * Document import, RAG chat, and information extraction.
 * All long-running AI operations run on background threads.
 */
public class MainView extends BorderPane {

    private final DocumentIngestionService ingestionService;
    private final DocumentService documentService;
    private final RagService ragService;
    private final ExtractionService extractionService;
    private final SemanticSearchService semanticSearchService;
    private final ChatService chatService;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    private final List<Document> documents = new ArrayList<>();
    private String importedDocumentText = null;
    private boolean documentIndexed = false;

    // Groq API key top bar controls
    private final PasswordField groqApiKeyField = new PasswordField();
    private final Button applyApiKeyButton = new Button("Apply");
    private final Label apiKeyStatusLabel = new Label("Not set");

    // Document section controls
    private final Label filenameLabel = new Label("No document imported");
    private final Label statusLabel = new Label("Status: Ready");
    private final Label pagesLabel = new Label("Pages: 0");
    private final Label chunksLabel = new Label("Chunks: 0");
    private final Button importButton = new Button("Import Document(s)");
    private final ProgressIndicator importProgress = new ProgressIndicator();

    // Document management controls (T9)
    private final Set<UUID> selectedDocumentIds = new LinkedHashSet<>();
    private final VBox documentListContainer = new VBox(6);
    private final Button selectAllButton = new Button("Select All");
    private final Button selectNoneButton = new Button("Select None");

    // RAG chat section controls
    private final TextArea questionField = new TextArea();
    private final Button sendButton = new Button("Send");
    private final TextArea answerArea = new TextArea();
    private final TextArea sourcesArea = new TextArea();
    private final ProgressIndicator ragProgress = new ProgressIndicator();

    // Extraction section controls
    private final ComboBox<ExtractionCategory> categoryCombo = new ComboBox<>();
    private final Button extractButton = new Button("Extract");
    private final TextArea extractionResultArea = new TextArea();
    private final TextArea extractionJsonArea = new TextArea();
    private final ProgressIndicator extractionProgress = new ProgressIndicator();

    public MainView(DocumentIngestionService ingestionService, DocumentService documentService,
                    RagService ragService, ExtractionService extractionService,
                    SemanticSearchService semanticSearchService, ChatService chatService) {
        this.ingestionService = ingestionService;
        this.documentService = documentService;
        this.ragService = ragService;
        this.extractionService = extractionService;
        this.semanticSearchService = semanticSearchService;
        this.chatService = chatService;

        initializeControls();
        buildLayout();
        setupEventHandlers();
        updateUiState();
        refreshDocumentList();
    }

    private void initializeControls() {
        groqApiKeyField.setPromptText("Paste gsk_... key here");
        groqApiKeyField.getStyleClass().add("password-field");
        applyApiKeyButton.getStyleClass().add("primary-button");
        apiKeyStatusLabel.getStyleClass().add("status-label");

        importButton.getStyleClass().add("primary-button");
        sendButton.getStyleClass().add("primary-button");
        extractButton.getStyleClass().add("primary-button");

        sendButton.setDisable(true);
        extractButton.setDisable(true);

        questionField.getStyleClass().add("text-area");
        questionField.setPromptText("Type your question about the document...");
        questionField.setPrefRowCount(3);
        questionField.setWrapText(true);

        answerArea.getStyleClass().add("text-area");
        answerArea.setEditable(false);
        answerArea.setWrapText(true);
        answerArea.setPrefRowCount(8);

        sourcesArea.getStyleClass().add("text-area");
        sourcesArea.setEditable(false);
        sourcesArea.setWrapText(true);
        sourcesArea.setPrefRowCount(6);

        extractionResultArea.getStyleClass().add("text-area");
        extractionResultArea.setEditable(false);
        extractionResultArea.setWrapText(true);
        extractionResultArea.setPrefRowCount(10);

        extractionJsonArea.getStyleClass().add("text-area");
        extractionJsonArea.setEditable(false);
        extractionJsonArea.setWrapText(true);
        extractionJsonArea.setPrefRowCount(10);
        extractionJsonArea.getStyleClass().add("mono-text-area");

        importProgress.setVisible(false);
        ragProgress.setVisible(false);
        extractionProgress.setVisible(false);

        categoryCombo.getStyleClass().add("combo-box-base");
        categoryCombo.getItems().addAll(ExtractionCategory.values());
        categoryCombo.setValue(ExtractionCategory.KEY_CONCEPTS);
        categoryCombo.setDisable(true);
    }

    private void buildLayout() {
        getStyleClass().add("main-view");

        VBox topContainer = new VBox(createApiKeyBar(), createDocumentSection());
        TabPane tabs = createTabs();
        VBox content = new VBox(topContainer, tabs);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setFitToHeight(false);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);

        setCenter(scrollPane);
    }

    private HBox createApiKeyBar() {
        HBox bar = new HBox(8);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 16, 8, 16));
        bar.getStyleClass().add("api-key-bar");

        Label keyLabel = new Label("Groq API Key:");
        keyLabel.getStyleClass().add("field-label");
        HBox.setHgrow(groqApiKeyField, Priority.ALWAYS);

        bar.getChildren().addAll(keyLabel, groqApiKeyField, applyApiKeyButton, apiKeyStatusLabel);
        return bar;
    }

    private VBox createDocumentSection() {
        VBox section = new VBox(12);
        section.getStyleClass().addAll("section", "card");
        section.setPadding(new Insets(16));

        Label title = new Label("A. Document");
        title.getStyleClass().add("section-title");

        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(16);
        infoGrid.setVgap(8);

        infoGrid.add(new Label("File:"), 0, 0);
        infoGrid.add(filenameLabel, 1, 0);
        infoGrid.add(new Label("Status:"), 0, 1);
        infoGrid.add(statusLabel, 1, 1);
        infoGrid.add(new Label("Pages:"), 0, 2);
        infoGrid.add(pagesLabel, 1, 2);
        infoGrid.add(new Label("Chunks:"), 0, 3);
        infoGrid.add(chunksLabel, 1, 3);

        HBox importBox = new HBox(12);
        importBox.setAlignment(Pos.CENTER_LEFT);
        importBox.getChildren().addAll(importButton, importProgress, new Label("Chunk size: 1000 chars, overlap: 150"));

        section.getChildren().addAll(title, infoGrid, importBox, createDocumentListSection(), new Separator());
        return section;
    }

    private VBox createDocumentListSection() {
        VBox section = new VBox(8);
        section.getStyleClass().addAll("section", "card");
        section.setPadding(new Insets(16));

        Label title = new Label("Imported Documents");
        title.getStyleClass().add("section-title");

        HBox selectBox = new HBox(8);
        selectBox.setAlignment(Pos.CENTER_LEFT);
        selectAllButton.getStyleClass().add("secondary-button");
        selectNoneButton.getStyleClass().add("secondary-button");
        selectBox.getChildren().addAll(new Label("Selection:"), selectAllButton, selectNoneButton);

        documentListContainer.getStyleClass().add("document-list");

        section.getChildren().addAll(title, selectBox, documentListContainer);
        return section;
    }

    private TabPane createTabs() {
        TabPane tabPane = new TabPane();
        tabPane.getStyleClass().add("main-tabs");

        Tab documentTab = new Tab("Document", createDocumentSection());
        documentTab.setClosable(false);

        Tab ragTab = new Tab("RAG Chat", createRagSection());
        ragTab.setClosable(false);

        Tab extractionTab = new Tab("Extraction", createExtractionSection());
        extractionTab.setClosable(false);

        tabPane.getTabs().addAll(documentTab, ragTab, extractionTab);
        return tabPane;
    }

    private VBox createRagSection() {
        VBox section = new VBox(12);
        section.getStyleClass().addAll("section", "card");
        section.setPadding(new Insets(16));

        Label title = new Label("B. RAG Chat");
        title.getStyleClass().add("section-title");

        Label hint = new Label("Ask a question about the imported document.");
        hint.getStyleClass().add("hint");

        HBox inputBox = new HBox(8);
        inputBox.setAlignment(Pos.CENTER_LEFT);
        questionField.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(questionField, Priority.ALWAYS);
        HBox.setHgrow(questionField, Priority.ALWAYS);
        inputBox.getChildren().addAll(questionField, sendButton, ragProgress);

        Label answerLabel = new Label("Answer:");
        answerLabel.getStyleClass().add("field-label");

        Label sourcesLabel = new Label("Sources:");
        sourcesLabel.getStyleClass().add("field-label");

        section.getChildren().addAll(title, hint, inputBox, answerLabel, answerArea, sourcesLabel, sourcesArea);
        return section;
    }

    private VBox createExtractionSection() {
        VBox section = new VBox(12);
        section.getStyleClass().addAll("section", "card");
        section.setPadding(new Insets(16));

        Label title = new Label("C. Information Extraction");
        title.getStyleClass().add("section-title");

        Label hint = new Label("Select a category and extract structured information from the document.");
        hint.getStyleClass().add("hint");

        HBox categoryBox = new HBox(12);
        categoryBox.setAlignment(Pos.CENTER_LEFT);
        categoryBox.getChildren().addAll(new Label("Category:"), categoryCombo, extractButton, extractionProgress);

        Label resultLabel = new Label("Results:");
        resultLabel.getStyleClass().add("field-label");

        TabPane resultTabs = new TabPane();
        Tab resultsTab = new Tab("Results", extractionResultArea);
        resultsTab.setClosable(false);
        Tab jsonTab = new Tab("JSON", extractionJsonArea);
        jsonTab.setClosable(false);
        resultTabs.getTabs().addAll(resultsTab, jsonTab);

        section.getChildren().addAll(title, hint, categoryBox, resultLabel, resultTabs);
        return section;
    }

    private void setupEventHandlers() {
        applyApiKeyButton.setOnAction(e -> applyGroqApiKey());
        importButton.setOnAction(e -> importFiles());
        sendButton.setOnAction(e -> askQuestion());
        extractButton.setOnAction(e -> extractInformation());
        selectAllButton.setOnAction(e -> selectAllDocuments());
        selectNoneButton.setOnAction(e -> selectNoDocuments());
    }

    private void applyGroqApiKey() {
        String key = groqApiKeyField.getText() != null ? groqApiKeyField.getText().trim() : "";
        if (key.isEmpty()) {
            apiKeyStatusLabel.setText("Not set");
            apiKeyStatusLabel.setStyle("-fx-text-fill: #c0392b; -fx-font-weight: bold;");
            return;
        }
        chatService.setGroqApiKey(key);
        apiKeyStatusLabel.setText("Ready");
        apiKeyStatusLabel.setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
    }

    private void importFiles() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Select Document(s)");
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("PDF and Word Documents", "*.pdf", "*.docx"),
                new FileChooser.ExtensionFilter("PDF Files", "*.pdf"),
                new FileChooser.ExtensionFilter("Word Files", "*.docx")
        );
        List<File> files = fileChooser.showOpenMultipleDialog(getScene().getWindow());
        if (files == null || files.isEmpty()) {
            return;
        }

        importButton.setDisable(true);
        importProgress.setVisible(true);
        statusLabel.setText("Status: Processing " + files.size() + " file(s)...");

        executor.submit(() -> {
            List<String> successes = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            int[] totalChunks = new int[1];

            for (File file : files) {
                try {
                    DocumentImportResult result = ingestionService.importDocument(file);

                    String type = file.getName().toLowerCase().endsWith(".docx") ? "docx" : "pdf";
                    Document document =
                            Document.fromLoaded(
                                    result.getFilename(), type,
                                    result.getPageCount(), result.getText());
                    document = documentService.add(document);
                    final UUID documentId = document.id();
                    List<DocumentChunk> chunksWithId = result.getChunks().stream()
                            .map(c -> c.assignedTo(documentId))
                            .toList();
                    documentService.storeChunks(documentId, chunksWithId);
                    semanticSearchService.indexDocuments(chunksWithId);

                    documents.add(document);
                    importedDocumentText = (importedDocumentText == null ? ""
                            : importedDocumentText + "\n") + result.getText();
                    totalChunks[0] += result.getChunkCount();

                    successes.add("OK: " + result.getFilename()
                            + " (" + result.getPageCount() + " page(s), "
                            + result.getChunkCount() + " chunk(s))");
                } catch (Exception ex) {
                    String message = ex instanceof org.mql.documentassistant.service.DocumentException
                            ? ((org.mql.documentassistant.service.DocumentException) ex).getUserMessage()
                            : ex.getMessage();
                    errors.add("ERROR: " + file.getName() + " - " + message);
                }
            }

            documentIndexed = !documents.isEmpty();

            Platform.runLater(() -> {
                importProgress.setVisible(false);
                importButton.setDisable(false);
                updateUiState();

                pagesLabel.setText("Pages: " + documents.stream()
                        .mapToInt(d -> d.text() == null ? 0 : 1).sum());
                chunksLabel.setText("Chunks: " + totalChunks[0]);
                filenameLabel.setText(documents.size() + " document(s) imported");
                statusLabel.setText(documentIndexed
                        ? "Status: Indexed (" + documents.size() + " document(s), " + totalChunks + " chunks)"
                        : "Status: Ready");

                StringBuilder summary = new StringBuilder();
                summary.append("Imported ").append(documents.size()).append(" document(s), ")
                        .append(totalChunks[0]).append(" chunk(s) total.\n\n");
                if (!successes.isEmpty()) {
                    summary.append("SUCCESS:\n");
                    successes.forEach(s -> summary.append("  ").append(s).append("\n"));
                }
                if (!errors.isEmpty()) {
                    summary.append("ERRORS:\n");
                    errors.forEach(e -> summary.append("  ").append(e).append("\n"));
                }

                sendButton.setDisable(!documentIndexed);
                extractButton.setDisable(!documentIndexed);
                categoryCombo.setDisable(!documentIndexed);

                refreshDocumentList();

                showInfo("Import Complete", summary.toString());
            });
        });
    }

    private void askQuestion() {
        if (!chatService.hasApiKey()) {
            answerArea.setText("Please enter your Groq API key first.");
            return;
        }
        String question = questionField.getText().trim();
        if (question.isEmpty() || !documentIndexed) {
            return;
        }

        sendButton.setDisable(true);
        ragProgress.setVisible(true);
        answerArea.clear();
        sourcesArea.clear();

        executor.submit(() -> {
            try {
                RagResponse response = ragService.answer(question);

                Platform.runLater(() -> {
                    answerArea.setText(response.answer());
                    sourcesArea.setText(formatSources(response.sources()));
                    ragProgress.setVisible(false);
                    sendButton.setDisable(false);
                    updateUiState();
                });

            } catch (Exception ex) {
                Platform.runLater(() -> {
                    answerArea.setText("Error: " + ex.getMessage());
                    ragProgress.setVisible(false);
                    sendButton.setDisable(false);
                    updateUiState();
                });
            }
        });
    }

    private void extractInformation() {
        if (!chatService.hasApiKey()) {
            extractionResultArea.setText("Please enter your Groq API key first.");
            return;
        }
        if (!documentIndexed || importedDocumentText == null) {
            return;
        }

        ExtractionCategory category = categoryCombo.getValue();

        extractButton.setDisable(true);
        extractionProgress.setVisible(true);
        extractionResultArea.clear();
        extractionJsonArea.clear();

        executor.submit(() -> {
            try {
                ExtractionResultDto extraction = extractionService.extract(importedDocumentText, category);

                Platform.runLater(() -> {
                    extractionProgress.setVisible(false);
                    extractButton.setDisable(false);
                    updateUiState();

                    StringBuilder sb = new StringBuilder();
                    switch (category) {
                        case KEY_CONCEPTS -> {
                            List<ConceptDto> concepts = extraction.concepts();
                            if (concepts.isEmpty()) {
                                sb.append("No key concepts found.\n");
                            } else {
                                for (ConceptDto c : concepts) {
                                    sb.append("• ").append(c.concept()).append("\n");
                                    sb.append("  Definition: ").append(c.definition()).append("\n");
                                    sb.append("  Page: ").append(c.pageNumber() != null ? c.pageNumber() : "N/A").append("\n\n");
                                }
                            }
                        }
                        case TECHNOLOGIES -> {
                            List<TechnologyDto> technologies = extraction.technologies();
                            if (technologies.isEmpty()) {
                                sb.append("No technologies found.\n");
                            } else {
                                for (TechnologyDto t : technologies) {
                                    sb.append("• ").append(t.technology()).append("\n");
                                    sb.append("  Page: ").append(t.pageNumber() != null ? t.pageNumber() : "N/A").append("\n\n");
                                }
                            }
                        }
                        case IMPORTANT_DATES -> {
                            List<DateDto> dates = extraction.dates();
                            if (dates.isEmpty()) {
                                sb.append("No dates found.\n");
                            } else {
                                for (DateDto d : dates) {
                                    sb.append("• ").append(d.date()).append("\n");
                                    sb.append("  Description: ").append(d.description()).append("\n");
                                    sb.append("  Page: ").append(d.pageNumber() != null ? d.pageNumber() : "N/A").append("\n\n");
                                }
                            }
                        }
                        case MAIN_CONCLUSIONS -> {
                            List<ConclusionDto> conclusions = extraction.conclusions();
                            if (conclusions.isEmpty()) {
                                sb.append("No conclusions found.\n");
                            } else {
                                for (ConclusionDto c : conclusions) {
                                    sb.append("• ").append(c.conclusion()).append("\n");
                                    sb.append("  Page: ").append(c.pageNumber() != null ? c.pageNumber() : "N/A").append("\n\n");
                                }
                            }
                        }
                    }
                    extractionResultArea.setText(sb.toString());
                    extractionJsonArea.setText(extraction.rawJson());

                    if (!extraction.parsedSuccessfully()) {
                        showWarning("Parsing Warning", extraction.parseError() != null ? extraction.parseError() : "Partial parse.");
                    }
                });

            } catch (Exception ex) {
                Platform.runLater(() -> {
                    extractionProgress.setVisible(false);
                    extractButton.setDisable(false);
                    extractionResultArea.setText("Error: " + ex.getMessage());
                    updateUiState();
                });
            }
        });
    }

    private String formatSources(List<SourceReference> sources) {
        if (sources == null || sources.isEmpty()) {
            return "No sources.";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sources.size(); i++) {
            SourceReference s = sources.get(i);
            sb.append("[").append(i + 1).append("] ")
              .append(s.documentName()).append(", page ").append(s.pageNumber())
              .append("\n    ")
              .append(s.passage().length() > 200 ? s.passage().substring(0, 200) + "..." : s.passage())
              .append("\n\n");
        }
        return sb.toString();
    }

    private void updateUiState() {
        sendButton.setDisable(!documentIndexed);
        extractButton.setDisable(!documentIndexed);
        categoryCombo.setDisable(!documentIndexed);
    }

    private void selectAllDocuments() {
        selectedDocumentIds.clear();
        for (Document doc : documents) {
            selectedDocumentIds.add(doc.id());
        }
        ragService.selectDocuments(selectedDocumentIds.isEmpty() ? null : selectedDocumentIds);
        refreshDocumentList();
    }

    private void selectNoDocuments() {
        selectedDocumentIds.clear();
        ragService.selectDocuments(null);
        refreshDocumentList();
    }

    private void refreshDocumentList() {
        documentListContainer.getChildren().clear();
        if (documents.isEmpty()) {
            documentListContainer.getChildren().add(new Label("No documents imported."));
            return;
        }
        for (Document doc : documents) {
            documentListContainer.getChildren().add(createDocumentRow(doc));
        }
    }

    private HBox createDocumentRow(Document doc) {
        HBox row = new HBox(8);
        row.getStyleClass().add("document-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(8, 12, 8, 12));

        CheckBox checkBox = new CheckBox();
        checkBox.setSelected(selectedDocumentIds.contains(doc.id()));
        checkBox.setOnAction(e -> {
            if (checkBox.isSelected()) {
                selectedDocumentIds.add(doc.id());
            } else {
                selectedDocumentIds.remove(doc.id());
            }
            ragService.selectDocuments(selectedDocumentIds.isEmpty() ? null : selectedDocumentIds);
        });

        Label infoLabel = new Label(
                doc.filename() + " (" + doc.type() + ") - "
                        + (doc.text() == null ? 0 : 1) + " page(s)"
        );

        Button deleteButton = new Button("Delete");
        deleteButton.setOnAction(e -> deleteDocument(doc));

        HBox.setHgrow(infoLabel, Priority.ALWAYS);
        row.getChildren().addAll(checkBox, infoLabel, deleteButton);
        return row;
    }

    private void deleteDocument(Document doc) {
        UUID docId = doc.id();
        executor.submit(() -> {
            try {
                semanticSearchService.removeDocumentChunks(docId);
                documentService.remove(docId);

                Platform.runLater(() -> {
                    documents.remove(doc);
                    selectedDocumentIds.remove(docId);
                    ragService.selectDocuments(selectedDocumentIds.isEmpty() ? null : selectedDocumentIds);
                    refreshDocumentList();

                    documentIndexed = !documents.isEmpty();
                    updateUiState();

                    pagesLabel.setText("Pages: " + documents.stream()
                            .mapToInt(d -> d.text() == null ? 0 : 1).sum());
                    filenameLabel.setText(documents.isEmpty()
                            ? "No document imported"
                            : documents.size() + " document(s) imported");
                    statusLabel.setText(documentIndexed
                            ? "Status: Indexed (" + documents.size() + " document(s))"
                            : "Status: Ready");

                    showInfo("Document Deleted", "Deleted: " + doc.filename());
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    showError("Delete Failed", "Could not delete document: " + ex.getMessage());
                });
            }
        });
    }

    private void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showWarning(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
