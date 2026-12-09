package dev.policypilot.document;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * DTO imutável com os metadados completos de um documento do catálogo.
 */
public record DocumentDetailResponse(
        UUID id,
        String title,
        String fileName,
        DocumentDepartment department,
        String sha256Hash,
        int chunkCount,
        DocumentStatus status,
        boolean duplicate,
        String uploadedBy,
        Instant createdAt) {

    public static DocumentDetailResponse from(KnowledgeDocument doc, boolean duplicate) {
        Objects.requireNonNull(doc, "doc must not be null");
        return new DocumentDetailResponse(
                doc.getId(),
                doc.getTitle(),
                doc.getFileName(),
                doc.getDepartment(),
                doc.getSha256Hash(),
                doc.getChunkCount(),
                doc.getStatus(),
                duplicate,
                doc.getUploadedBy(),
                doc.getCreatedAt());
    }
}
