package dev.policypilot.document;

import java.util.Objects;

/**
 * Resultado interno de {@link DocumentService#upload} distinguindo criação ({@code 201})
 * de deduplicação idempotente ({@code 200}).
 */
public record DocumentUploadResult(
        DocumentDetailResponse document,
        boolean created) {

    public DocumentUploadResult {
        Objects.requireNonNull(document, "document must not be null");
    }
}
