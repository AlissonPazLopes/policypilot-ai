package dev.policypilot.chat;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Resposta estruturada do copiloto RAG com citações rastreáveis, ferramentas executadas e latência.
 */
@Schema(description = "Resposta do copiloto RAG com citações de fontes autorizadas")
public record ChatResponse(
        @Schema(description = "Identificador da conversa")
        UUID conversationId,
        @Schema(description = "Resposta gerada pelo copiloto ou mensagem segura de fallback")
        String answer,
        @Schema(description = "Indica se a resposta foi fundamentada em políticas autorizadas")
        boolean grounded,
        @Schema(description = "Lista de trechos citados como evidência")
        List<CitationResponse> citations,
        @Schema(description = "Ferramentas invocadas durante a resposta")
        List<ToolExecutionResponse> toolsExecuted,
        @Schema(description = "Latência total do processamento em milissegundos", example = "42")
        long latencyMs) {

    public ChatResponse {
        citations = citations == null ? List.of() : List.copyOf(citations);
        toolsExecuted = toolsExecuted == null ? List.of() : List.copyOf(toolsExecuted);
    }
}
