package org.mql.documentassistant.service;

import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;

@Service
public class DefaultDocumentLoaderRegistry implements DocumentLoaderRegistry {

    private final List<DocumentLoader> loaders;

    public DefaultDocumentLoaderRegistry(List<DocumentLoader> loaders) {
        this.loaders = List.copyOf(loaders);
    }

    @Override
    public boolean supports(String extension) {
        String normalized = normalize(extension);
        return loaders.stream().anyMatch(loader -> loader.supports(normalized));
    }

    @Override
    public LoadedDocument load(File file) throws DocumentImportException {
        String extension = normalize(extensionOf(file));
        DocumentLoader loader = loaders.stream()
                .filter(l -> l.supports(extension))
                .findFirst()
                .orElseThrow(() -> new DocumentImportException(
                        "Unsupported file type: '" + extension + "' for file: " + file.getName()));
        return loader.load(file);
    }

    private static String normalize(String extension) {
        if (extension == null) {
            return "";
        }
        String e = extension.trim().toLowerCase();
        return e.startsWith(".") ? e.substring(1) : e;
    }

    private static String extensionOf(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }
}
