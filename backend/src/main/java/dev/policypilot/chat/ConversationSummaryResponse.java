package dev.policypilot.chat;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Resumo de conversa retornado por {@code GET /api/v1/chat/conversations}.
 */
@Schema(description = "Resumo de uma conversa do usuário autenticado")
public record ConversationSummaryResponse(
        @Schema(description = "Identificador único da conversa")
        UUID id,
        @Schema(description = "Título resumido derivado da primeira pergunta")
        String title,
        @Schema(description = "Total de mensagens registradas na conversa", example = "4")
        int messageCount,
        @Schema(description = "Instante de criação da conversa")
        Instant createdAt,
        @Schema(description = "Instante da última interação na conversa")
        Instant updatedAt) {

    public static ConversationSummaryResponse from(ChatConversation conversation) {
        return new ConversationSummaryResponse(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getMessageCount(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt());
    }
}
