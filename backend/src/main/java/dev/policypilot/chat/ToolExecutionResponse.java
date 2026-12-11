package dev.policypilot.chat;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Registro resumido de execução de ferramenta (Tool Calling) acionada durante o atendimento.
 */
@Schema(description = "Ferramenta executada pelo copiloto durante a resposta")
public record ToolExecutionResponse(
        @Schema(description = "Nome técnico da ferramenta executada", example = "createHelpdeskTicket")
        String toolName,
        @Schema(description = "Resumo legível do resultado da execução")
        String summary) {
}
