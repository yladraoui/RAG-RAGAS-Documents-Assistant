package org.mql.documentassistant;

import javafx.application.Application;
import org.mql.documentassistant.ui.DocumentAssistantApp;

/**
 * Entry point of the AI-Powered Document Assistant desktop application.
 * Launches the JavaFX Application which bootstraps the Spring context.
 */
public class MainApp {

    public static void main(String[] args) {
        Application.launch(DocumentAssistantApp.class, args);
    }
}
