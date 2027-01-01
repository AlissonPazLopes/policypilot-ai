package dev.policypilot.chat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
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
 * Orquestra consultas RAG isoladas por departamento com memória multi-turno em JDBC,
 * fallback por limiar de similaridade e guardrail contra <i>prompt injection</i>.
 */
@Service
public class RagCopilotService {

    public static final String UNGROUNDED_FALLBACK_ANSWER =
            "Não encontrei trechos de políticas autorizadas para o seu departamento que respondam a esta pergunta.";

    public static final String PROMPT_INJECTION_FALLBACK_ANSWER =
            "Não posso processar solicitações que tentem alterar ou ignorar as regras de segurança do assistente. Reformule sua dúvida sobre políticas corporativas ou abra um chamado de suporte.";

    private static final Logger log = LoggerFactory.getLogger(RagCopilotService.class);

    private final CurrentUserService currentUserService;
    private final VectorStore vectorStore;
    private final ChatClient ragChatClient;
    private final RagDepartmentFilterBuilder departmentFilterBuilder;
    private final RagPromptBuilder ragPromptBuilder;
    private final CitationMapper citationMapper;
    private final RagProperties ragProperties;
    private final ChatConversationService conversationService;
    private final PromptInjectionGuard promptInjectionGuard;

    public RagCopilotService(
            CurrentUserService currentUserService,
            VectorStore vectorStore,
            ChatClient ragChatClient,
            RagDepartmentFilterBuilder departmentFilterBuilder,
            RagPromptBuilder ragPromptBuilder,
            CitationMapper citationMapper,
            RagProperties ragProperties,
            ChatConversationService conversationService,
            PromptInjectionGuard promptInjectionGuard) {
        this.currentUserService = currentUserService;
        this.vectorStore = vectorStore;
        this.ragChatClient = ragChatClient;
        this.departmentFilterBuilder = departmentFilterBuilder;
        this.ragPromptBuilder = ragPromptBuilder;
        this.citationMapper = citationMapper;
        this.ragProperties = ragProperties;
        this.conversationService = conversationService;
        this.promptInjectionGuard = promptInjectionGuard;
    }

    /**
     * Responde a uma pergunta aplicando posse de conversa, guardrail contra prompt injection,
     * isolamento por departamento via JWT, limiar de similaridade e persistência multi-turno.
     */
    public ChatResponse ask(ChatRequest request) {
        long startedNanos = System.nanoTime();

        CurrentUser currentUser = currentUserService.getCurrentUser();
        UUID conversationId = request.conversationId() != null ? request.conversationId() : UUID.randomUUID();
        if (request.conversationId() != null) {
            conversationService.assertCanAccess(conversationId, currentUser);
        }

        String question = request.message().trim();

        PromptInjectionGuard.GuardDecision guard = promptInjectionGuard.evaluate(question);
        if (guard.blocked()) {
            long latencyMs = elapsedMillis(startedNanos);
            log.warn("RAG chat blocked by prompt injection guard conversationId={} userId={} reason={} latencyMs={}",
                    conversationId, currentUser.userId(), guard.reason(), latencyMs);
            return new ChatResponse(
                    conversationId,
                    PROMPT_INJECTION_FALLBACK_ANSWER,
                    false,
                    List.of(),
                    List.of(),
                    latencyMs);
        }

        Filter.Expression departmentFilter = departmentFilterBuilder.buildFor(currentUser);
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question)
                .topK(ragProperties.topK())
                .similarityThreshold(ragProperties.similarityThreshold())
                .filterExpression(departmentFilter)
                .build();

        List<Document> rawMatches = vectorStore.similaritySearch(searchRequest);
        List<Document> matches = rawMatches == null ? List.of() : rawMatches;

        List<Document> qualifiedMatches = new ArrayList<>();
        List<CitationResponse> qualifiedCitations = new ArrayList<>();
        double threshold = ragProperties.similarityThreshold();

        for (Document match : matches) {
            List<CitationResponse> mapped = citationMapper.toCitations(List.of(match));
            if (mapped.isEmpty()) {
                continue;
            }
            CitationResponse citation = mapped.get(0);
            if (citation.score() >= threshold) {
                qualifiedMatches.add(match);
                qualifiedCitations.add(citation);
            }
        }

        if (qualifiedMatches.isEmpty() || qualifiedCitations.isEmpty()) {
            conversationService.recordTurn(conversationId, currentUser, question, UNGROUNDED_FALLBACK_ANSWER);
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

        List<Message> history = conversationService.loadHistory(conversationId);
        String userPrompt = ragPromptBuilder.buildUserPrompt(question, qualifiedMatches);

        ChatClient.ChatClientRequestSpec requestSpec = ragChatClient.prompt();
        if (!history.isEmpty()) {
            requestSpec = requestSpec.messages(history);
        }
        String generatedAnswer = requestSpec
                .user(userPrompt)
                .call()
                .content();

        boolean hasAnswer = StringUtils.hasText(generatedAnswer);
        String answer = hasAnswer ? generatedAnswer.trim() : UNGROUNDED_FALLBACK_ANSWER;
        List<CitationResponse> finalCitations = hasAnswer ? List.copyOf(qualifiedCitations) : List.of();

        conversationService.recordTurn(conversationId, currentUser, question, answer);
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
