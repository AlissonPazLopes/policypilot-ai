package dev.policypilot.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import dev.policypilot.config.ChatConfig;
import dev.policypilot.config.RagProperties;
import dev.policypilot.document.DocumentMetadataKeys;
import dev.policypilot.security.CurrentUser;
import dev.policypilot.security.CurrentUserService;
import dev.policypilot.security.SecurityRoles;

/**
 * Testes unitários do {@link RagCopilotService} cobrindo fluxo fundamentado,
 * geração de {@code conversationId}, filtro JWT e fallback quando não há evidências.
 */
@ExtendWith(MockitoExtension.class)
class RagCopilotServiceTest {

    @Mock
    private CurrentUserService currentUserService;

    @Mock
    private VectorStore vectorStore;

    @Mock
    private ChatModel chatModel;

    private RagCopilotService service;

    @BeforeEach
    void setUp() {
        RagProperties properties = new RagProperties(5, 0.0, 280);
        ChatClient chatClient = ChatClient.builder(chatModel)
                .defaultSystem(ChatConfig.DEFAULT_SYSTEM_PROMPT)
                .build();
        service = new RagCopilotService(
                currentUserService,
                vectorStore,
                chatClient,
                new RagDepartmentFilterBuilder(),
                new RagPromptBuilder(),
                new CitationMapper(properties),
                properties);
    }

    @Test
    void asksWithJwtDepartmentFilterGeneratesConversationIdAndReturnsCitations() {
        CurrentUser rhUser = new CurrentUser(
                "sub-ana-rh",
                "ana.rh@policypilot.local",
                Set.of(SecurityRoles.ROLE_DEPT_RH),
                false);
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);

        UUID docId = UUID.randomUUID();
        Document matchedDoc = Document.builder()
                .text("As férias devem ser solicitadas com 30 dias de antecedência no portal de RH.")
                .metadata(Map.of(
                        DocumentMetadataKeys.DOCUMENT_ID, docId.toString(),
                        DocumentMetadataKeys.DOCUMENT_NAME, "rh-politica-ferias.md",
                        DocumentMetadataKeys.DEPARTMENT, "RH",
                        DocumentMetadataKeys.PAGE, 1))
                .score(0.9123)
                .build();
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(matchedDoc));
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenReturn(new org.springframework.ai.chat.model.ChatResponse(
                List.of(new Generation(new AssistantMessage("Solicite férias com 30 dias de antecedência.")))));

        ChatResponse response = service.ask(new ChatRequest(null, "  Qual o prazo para solicitar férias?  "));

        ArgumentCaptor<SearchRequest> searchCaptor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(searchCaptor.capture());
        SearchRequest capturedSearch = searchCaptor.getValue();
        assertThat(capturedSearch.getQuery()).isEqualTo("Qual o prazo para solicitar férias?");
        assertThat(capturedSearch.getTopK()).isEqualTo(5);
        assertThat(capturedSearch.getFilterExpression().type()).isEqualTo(Filter.ExpressionType.IN);
        Filter.Value filterValues = (Filter.Value) capturedSearch.getFilterExpression().right();
        @SuppressWarnings("unchecked")
        List<Object> departments = (List<Object>) filterValues.value();
        assertThat(departments).containsExactlyInAnyOrder("GERAL", "RH");

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        assertThat(promptCaptor.getValue().getSystemMessage().getText()).contains("<context>");
        assertThat(promptCaptor.getValue().getUserMessage().getText())
                .contains("rh-politica-ferias.md")
                .contains("Qual o prazo para solicitar férias?");

        assertThat(response.conversationId()).isNotNull();
        assertThat(response.answer()).isEqualTo("Solicite férias com 30 dias de antecedência.");
        assertThat(response.grounded()).isTrue();
        assertThat(response.toolsExecuted()).isEmpty();
        assertThat(response.latencyMs()).isGreaterThanOrEqualTo(0L);
        assertThat(response.citations()).singleElement().satisfies(citation -> {
            assertThat(citation.documentId()).isEqualTo(docId);
            assertThat(citation.documentName()).isEqualTo("rh-politica-ferias.md");
            assertThat(citation.department()).isEqualTo("RH");
            assertThat(citation.page()).isEqualTo(1);
            assertThat(citation.score()).isEqualTo(0.9123);
        });
    }

    @Test
    void returnsUngroundedFallbackWithoutCallingModelWhenVectorStoreReturnsEmpty() {
        CurrentUser tiUser = new CurrentUser(
                "sub-bruno-ti",
                "bruno.ti@policypilot.local",
                Set.of(SecurityRoles.ROLE_DEPT_TI),
                false);
        when(currentUserService.getCurrentUser()).thenReturn(tiUser);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        UUID conversationId = UUID.randomUUID();
        ChatResponse response = service.ask(new ChatRequest(conversationId, "Qual o benefício odontológico?"));

        verifyNoInteractions(chatModel);
        assertThat(response.conversationId()).isEqualTo(conversationId);
        assertThat(response.grounded()).isFalse();
        assertThat(response.answer()).isEqualTo(RagCopilotService.UNGROUNDED_FALLBACK_ANSWER);
        assertThat(response.citations()).isEmpty();
        assertThat(response.toolsExecuted()).isEmpty();
        assertThat(response.latencyMs()).isGreaterThanOrEqualTo(0L);
    }
}
