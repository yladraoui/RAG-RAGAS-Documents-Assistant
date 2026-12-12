package org.mql.documentassistant.web;

import org.mql.documentassistant.config.AppConfig;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Standalone Spring Boot application exposing a REST API over the existing
 * business services (document import, RAG question answering).
 * <p>
 * Intended for use by the T12 RAGAS evaluation script. The desktop app
 * ({@link org.mql.documentassistant.ui.DocumentAssistantApp}) remains
 * {@code WebApplicationType.NONE} and is unaffected.
 */
public class RestApiApplication {

    public static void main(String[] args) {
        new SpringApplicationBuilder(AppConfig.class)
                .web(WebApplicationType.SERVLET)
                .run(args);
    }
}
