package dev.policypilot.document;

/**
 * Ciclo de vida do processamento de um documento no catálogo e no {@code pgvector}.
 */
public enum DocumentStatus {
    PENDING,
    INDEXED,
    FAILED
}
