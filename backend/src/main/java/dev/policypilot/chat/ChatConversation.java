package dev.policypilot.chat;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Entidade JPA que registra a posse de cada conversa do copiloto RAG para isolamento
 * estrito entre usuários autenticados ({@code V3__chat_memory.sql}).
 */
@Entity
@Table(name = "chat_conversations")
public class ChatConversation {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 255)
    private String userId;

    @Column(name = "user_email", nullable = false, length = 255)
    private String userEmail;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "message_count", nullable = false)
    private int messageCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ChatConversation() {
    }

    public ChatConversation(
            UUID id,
            String userId,
            String userEmail,
            String title,
            int messageCount,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.userEmail = Objects.requireNonNull(userEmail, "userEmail must not be null");
        this.title = Objects.requireNonNull(title, "title must not be null");
        this.messageCount = Math.max(0, messageCount);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public String getTitle() {
        return title;
    }

    public int getMessageCount() {
        return messageCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isOwnedBy(String userId) {
        return this.userId.equals(userId);
    }

    public void recordMessages(int addedCount, Instant timestamp) {
        if (addedCount < 0) {
            throw new IllegalArgumentException("addedCount must be >= 0");
        }
        this.messageCount += addedCount;
        this.updatedAt = Objects.requireNonNull(timestamp, "timestamp must not be null");
    }
}
