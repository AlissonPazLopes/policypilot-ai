package dev.policypilot.chat;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
 * Endpoints REST do copiloto RAG com isolamento por departamento e memória de conversa
 * ({@code /api/v1/chat}).
 */
@RestController
@RequestMapping("/api/v1/chat")
@Tag(name = "Chat", description = "Copiloto RAG com isolamento por departamento, memória JDBC e citações estruturadas")
public class ChatController {

    private final RagCopilotService ragCopilotService;
    private final ChatConversationService conversationService;

    public ChatController(RagCopilotService ragCopilotService, ChatConversationService conversationService) {
        this.ragCopilotService = ragCopilotService;
        this.conversationService = conversationService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Envia uma pergunta ao copiloto RAG respeitando o escopo de departamentos do JWT")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resposta gerada com citações estruturadas ou fallback seguro",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ChatResponse.class))),
            @ApiResponse(responseCode = "400", description = "Payload inválido (ex.: mensagem em branco)",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Conversa pertence a outro usuário",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return ragCopilotService.ask(request);
    }

    @GetMapping(path = "/conversations", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Lista as conversas do usuário autenticado ordenadas pela interação mais recente")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Lista de resumos das conversas do usuário"),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public List<ConversationSummaryResponse> listConversations() {
        return conversationService.listMyConversations();
    }

    @GetMapping(path = "/conversations/{id}/messages", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Retorna o histórico de mensagens persistido via JDBC Chat Memory para uma conversa do usuário")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Mensagens da conversa em ordem cronológica"),
            @ApiResponse(responseCode = "401", description = "Não autenticado",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "403", description = "Conversa pertence a outro usuário",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Conversa não encontrada",
                    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    public List<ConversationMessageResponse> getConversationMessages(@PathVariable UUID id) {
        return conversationService.getConversationMessages(id);
    }
}
