package dev.policypilot.chat;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Citação estruturada de um trecho de política corporativa retornado pelo {@code pgvector}.
 */
@Schema(description = "Citação de fonte recuperada pelo mecanismo RAG")
public record CitationResponse(
        @Schema(description = "Identificador único do documento no catálogo", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID documentId,
        @Schema(description = "Nome do arquivo original do documento", example = "rh-politica-ferias.pdf")
        String documentName,
        @Schema(description = "Departamento proprietário do documento", example = "RH")
        String department,
        @Schema(description = "Número da página de origem (base 1)", example = "2")
        int page,
        @Schema(description = "Trecho relevante extraído do chunk indexado")
        String excerpt,
        @Schema(description = "Score normalizado de similaridade semântica (0.0 a 1.0)", example = "0.89")
        double score) {
}
