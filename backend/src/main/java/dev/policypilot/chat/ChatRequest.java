package dev.policypilot.chat;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Payload de entrada do endpoint {@code POST /api/v1/chat}.
 *
 * <p>O departamento autorizado nunca é aceito do corpo da requisição: é derivado
 * exclusivamente das roles do JWT validado no servidor.</p>
 */
@Schema(description = "Requisição de pergunta ao copiloto RAG")
public record ChatRequest(
        @Schema(description = "Identificador da conversa (opcional; gerado automaticamente se omitido)", nullable = true)
        UUID conversationId,
        @Schema(description = "Pergunta do usuário em linguagem natural", example = "Qual o prazo mínimo para solicitar férias?")
        @NotBlank(message = "must not be blank")
        @Size(max = 2000, message = "must not exceed 2000 characters")
        String message) {
}
