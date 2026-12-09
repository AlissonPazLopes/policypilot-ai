package dev.policypilot.document;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * DTO imutável resumido para listagens paginadas em {@code GET /api/v1/documents}.
 */
public record DocumentSummaryResponse(
        UUID id,
        String title,
        String fileName,
        DocumentDepartment department,
        int chunkCount,
        DocumentStatus status,
        Instant createdAt) {

    public static DocumentSummaryResponse from(KnowledgeDocument doc) {
        Objects.requireNonNull(doc, "doc must not be null");
        return new DocumentSummaryResponse(
                doc.getId(),
                doc.getTitle(),
                doc.getFileName(),
                doc.getDepartment(),
                doc.getChunkCount(),
                doc.getStatus(),
                doc.getCreatedAt());
    }
}
