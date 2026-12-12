package org.mql.documentassistant.service;

import java.io.File;

/**
 * Registry that selects the right {@link DocumentLoader} for a given file type.
 *
 * <p>Spring injects every {@link DocumentLoader} bean into the registry, so adding
 * support for a new file type only requires a new loader implementation — no change
 * to this class or to any business code (Open/Closed principle).
 */
public interface DocumentLoaderRegistry {

    boolean supports(String extension);

    LoadedDocument load(File file) throws DocumentImportException;
}
