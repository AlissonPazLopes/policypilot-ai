package dev.policypilot.document;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Entidade JPA mapeada para a tabela {@code knowledge_documents} ({@code V1__init_schema.sql}).
 */
@Entity
@Table(name = "knowledge_documents")
public class KnowledgeDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "department", nullable = false, length = 32)
    private DocumentDepartment department;

    @Column(name = "sha256_hash", nullable = false, unique = true, length = 64)
    private String sha256Hash;

    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private DocumentStatus status;

    @Column(name = "uploaded_by", nullable = false, length = 255)
    private String uploadedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected KnowledgeDocument() {
    }

    public KnowledgeDocument(
            String title,
            String fileName,
            String contentType,
            DocumentDepartment department,
            String sha256Hash,
            int chunkCount,
            DocumentStatus status,
            String uploadedBy,
            Instant createdAt) {
        this.title = Objects.requireNonNull(title, "title must not be null");
        this.fileName = Objects.requireNonNull(fileName, "fileName must not be null");
        this.contentType = Objects.requireNonNull(contentType, "contentType must not be null");
        this.department = Objects.requireNonNull(department, "department must not be null");
        this.sha256Hash = Objects.requireNonNull(sha256Hash, "sha256Hash must not be null");
        this.chunkCount = chunkCount;
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.uploadedBy = Objects.requireNonNull(uploadedBy, "uploadedBy must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public DocumentDepartment getDepartment() {
        return department;
    }

    public String getSha256Hash() {
        return sha256Hash;
    }

    public int getChunkCount() {
        return chunkCount;
    }

    public DocumentStatus getStatus() {
        return status;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Marca o documento como indexado no {@code pgvector} com a quantidade final de chunks.
     */
    public void markIndexed(int chunkCount) {
        if (chunkCount < 0) {
            throw new IllegalArgumentException("chunkCount must be >= 0");
        }
        this.chunkCount = chunkCount;
        this.status = DocumentStatus.INDEXED;
    }

    /**
     * Marca o documento como falho durante a etapa de extração/vetorização.
     */
    public void markFailed() {
        this.status = DocumentStatus.FAILED;
    }
}
