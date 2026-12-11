package dev.policypilot.chat;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Endpoint REST do copiloto RAG com isolamento por departamento ({@code POST /api/v1/chat}).
 */
@RestController
@RequestMapping("/api/v1/chat")
@Tag(name = "Chat", description = "Copiloto RAG com isolamento por departamento e citações estruturadas")
public class ChatController {

    private final RagCopilotService ragCopilotService;

    public ChatController(RagCopilotService ragCopilotService) {
        this.ragCopilotService = ragCopilotService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Envia uma pergunta ao copiloto RAG respeitando o escopo de departamentos do JWT")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resposta gerada com citações estruturadas",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ChatResponse.class))),
            @ApiResponse(responseCode = "400", description = "Payload inválido (ex.: mensagem em branco)",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return ragCopilotService.ask(request);
    }
}
