package dev.policypilot.chat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import dev.policypilot.config.RagProperties;
import dev.policypilot.security.CurrentUser;
import dev.policypilot.security.CurrentUserService;

/**
 * Orquestra consultas RAG isoladas por departamento: resolve o usuário pelo JWT,
 * consulta o {@link VectorStore} filtrado por {@code department in [...]}, gera resposta
 * via {@link ChatClient} e retorna citações estruturadas com latência aferida.
 */
@Service
public class RagCopilotService {

    public static final String UNGROUNDED_FALLBACK_ANSWER =
            "Não encontrei trechos de políticas autorizadas para o seu departamento que respondam a esta pergunta.";

    private static final Logger log = LoggerFactory.getLogger(RagCopilotService.class);

    private final CurrentUserService currentUserService;
    private final VectorStore vectorStore;
    private final ChatClient ragChatClient;
    private final RagDepartmentFilterBuilder departmentFilterBuilder;
    private final RagPromptBuilder ragPromptBuilder;
    private final CitationMapper citationMapper;
    private final RagProperties ragProperties;

    public RagCopilotService(
            CurrentUserService currentUserService,
            VectorStore vectorStore,
            ChatClient ragChatClient,
            RagDepartmentFilterBuilder departmentFilterBuilder,
            RagPromptBuilder ragPromptBuilder,
            CitationMapper citationMapper,
            RagProperties ragProperties) {
        this.currentUserService = currentUserService;
        this.vectorStore = vectorStore;
        this.ragChatClient = ragChatClient;
        this.departmentFilterBuilder = departmentFilterBuilder;
        this.ragPromptBuilder = ragPromptBuilder;
        this.citationMapper = citationMapper;
        this.ragProperties = ragProperties;
    }

    /**
     * Responde a uma pergunta aplicando isolamento por departamento derivado exclusivamente do JWT.
     */
    public ChatResponse ask(ChatRequest request) {
        long startedNanos = System.nanoTime();

        CurrentUser currentUser = currentUserService.getCurrentUser();
        UUID conversationId = request.conversationId() != null ? request.conversationId() : UUID.randomUUID();
        String question = request.message().trim();

        Filter.Expression departmentFilter = departmentFilterBuilder.buildFor(currentUser);
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question)
                .topK(ragProperties.topK())
                .similarityThreshold(ragProperties.similarityThreshold())
                .filterExpression(departmentFilter)
                .build();

        List<Document> rawMatches = vectorStore.similaritySearch(searchRequest);
        List<Document> matches = rawMatches == null ? List.of() : rawMatches;
        List<CitationResponse> citations = citationMapper.toCitations(matches);

        if (matches.isEmpty() || citations.isEmpty()) {
            long latencyMs = elapsedMillis(startedNanos);
            log.info("RAG chat completed ungrounded conversationId={} userId={} allowedDepartments={} latencyMs={}",
                    conversationId, currentUser.userId(), currentUser.allowedDepartments(), latencyMs);
            return new ChatResponse(
                    conversationId,
                    UNGROUNDED_FALLBACK_ANSWER,
                    false,
                    List.of(),
                    List.of(),
                    latencyMs);
        }

        String userPrompt = ragPromptBuilder.buildUserPrompt(question, matches);
        String generatedAnswer = ragChatClient.prompt()
                .user(userPrompt)
                .call()
                .content();

        boolean hasAnswer = StringUtils.hasText(generatedAnswer);
        String answer = hasAnswer ? generatedAnswer.trim() : UNGROUNDED_FALLBACK_ANSWER;
        List<CitationResponse> finalCitations = hasAnswer ? citations : List.of();
        long latencyMs = elapsedMillis(startedNanos);

        log.info("RAG chat completed conversationId={} userId={} allowedDepartments={} grounded={} citations={} latencyMs={}",
                conversationId, currentUser.userId(), currentUser.allowedDepartments(), hasAnswer,
                finalCitations.size(), latencyMs);

        return new ChatResponse(
                conversationId,
                answer,
                hasAnswer,
                finalCitations,
                List.of(),
                latencyMs);
    }

    private static long elapsedMillis(long startedNanos) {
        return Math.max(0L, Duration.ofNanos(System.nanoTime() - startedNanos).toMillis());
    }
}
