package dev.policypilot.chat;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Mensagem individual do histórico persistido via JDBC Chat Memory.
 */
@Schema(description = "Mensagem pertencente ao histórico de uma conversa")
public record ConversationMessageResponse(
        @Schema(description = "Papel do autor da mensagem (USER, ASSISTANT, SYSTEM, TOOL)", example = "USER")
        String role,
        @Schema(description = "Conteúdo textual da mensagem")
        String content,
        @Schema(description = "Instante em que a mensagem foi gravada")
        Instant timestamp) {
}
