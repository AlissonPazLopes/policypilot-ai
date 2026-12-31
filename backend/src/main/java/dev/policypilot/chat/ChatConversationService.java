package dev.policypilot.chat;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import dev.policypilot.common.api.ResourceNotFoundException;
import dev.policypilot.security.CurrentUser;
import dev.policypilot.security.CurrentUserService;

/**
 * Gerencia metadados de posse e histórico multi-turno das conversas sobre JDBC {@link ChatMemory},
 * garantindo isolamento estrito entre usuários autenticados.
 */
@Service
public class ChatConversationService {

    private static final int MAX_TITLE_LENGTH = 120;
    private static final String ELLIPSIS = "...";
    private static final String FORBIDDEN_MESSAGE = "You do not have permission to access this conversation";

    private final ChatConversationRepository conversationRepository;
    private final ChatMemory chatMemory;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public ChatConversationService(
            ChatConversationRepository conversationRepository,
            ChatMemory chatMemory,
            CurrentUserService currentUserService,
            Clock clock) {
        this.conversationRepository = conversationRepository;
        this.chatMemory = chatMemory;
        this.currentUserService = currentUserService;
        this.clock = clock;
    }

    /**
     * Bloqueia o acesso caso a conversa já exista e pertença a outro usuário.
     */
    @Transactional(readOnly = true)
    public void assertCanAccess(UUID conversationId, CurrentUser currentUser) {
        conversationRepository.findById(conversationId).ifPresent(conversation -> {
            if (!conversation.isOwnedBy(currentUser.userId())) {
                throw new AccessDeniedException(FORBIDDEN_MESSAGE);
            }
        });
    }

    /**
     * Carrega a janela de mensagens anteriores da conversa armazenada no JDBC Chat Memory.
     */
    @Transactional(readOnly = true)
    public List<Message> loadHistory(UUID conversationId) {
        List<Message> messages = chatMemory.get(conversationId.toString());
        return messages == null ? List.of() : messages;
    }

    /**
     * Persiste um turno limpo ({@code USER} + {@code ASSISTANT}) na memória JDBC e atualiza
     * os metadados de posse/contagem da conversa.
     */
    @Transactional
    public void recordTurn(UUID conversationId, CurrentUser currentUser, String userMessage, String assistantMessage) {
        Instant now = Instant.now(clock);
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .map(existing -> {
                    if (!existing.isOwnedBy(currentUser.userId())) {
                        throw new AccessDeniedException(FORBIDDEN_MESSAGE);
                    }
                    return existing;
                })
                .orElseGet(() -> new ChatConversation(
                        conversationId,
                        currentUser.userId(),
                        currentUser.email(),
                        buildTitle(userMessage),
                        0,
                        now,
                        now));

        chatMemory.add(conversationId.toString(), List.of(
                new UserMessage(userMessage),
                new AssistantMessage(assistantMessage)));
        conversation.recordMessages(2, now);
        conversationRepository.save(conversation);
    }

    /**
     * Lista os resumos de todas as conversas pertencentes ao usuário autenticado.
     */
    @Transactional(readOnly = true)
    public List<ConversationSummaryResponse> listMyConversations() {
        CurrentUser currentUser = currentUserService.getCurrentUser();
        return conversationRepository.findByUserIdOrderByUpdatedAtDesc(currentUser.userId()).stream()
                .map(ConversationSummaryResponse::from)
                .toList();
    }

    /**
     * Retorna o histórico de mensagens de uma conversa pertencente ao usuário autenticado.
     */
    @Transactional(readOnly = true)
    public List<ConversationMessageResponse> getConversationMessages(UUID conversationId) {
        CurrentUser currentUser = currentUserService.getCurrentUser();
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found: " + conversationId));

        if (!conversation.isOwnedBy(currentUser.userId())) {
            throw new AccessDeniedException(FORBIDDEN_MESSAGE);
        }

        List<Message> messages = loadHistory(conversationId);
        return messages.stream()
                .map(msg -> new ConversationMessageResponse(
                        msg.getMessageType().name(),
                        msg.getText(),
                        extractTimestamp(msg, conversation.getUpdatedAt())))
                .toList();
    }

    private static Instant extractTimestamp(Message message, Instant fallback) {
        Map<String, Object> metadata = message.getMetadata();
        if (metadata != null) {
            Object raw = metadata.get(JdbcChatMemoryRepository.CONVERSATION_TS);
            if (raw instanceof Instant instant) {
                return instant;
            }
        }
        return fallback;
    }

    private static String buildTitle(String userMessage) {
        if (!StringUtils.hasText(userMessage)) {
            return "Nova conversa";
        }
        String normalized = userMessage.trim().replaceAll("\\s+", " ");
        if (normalized.length() <= MAX_TITLE_LENGTH) {
            return normalized;
        }
        return normalized.substring(0, MAX_TITLE_LENGTH - ELLIPSIS.length()).trim() + ELLIPSIS;
    }
}
