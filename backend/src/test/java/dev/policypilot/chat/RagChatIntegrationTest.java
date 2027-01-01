package dev.policypilot.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import dev.policypilot.document.DocumentRepository;
import dev.policypilot.support.OfflineAiTestConfiguration;
import dev.policypilot.support.PostgresTestcontainersConfiguration;
import dev.policypilot.support.TestJwtFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Testes de integração offline (Testcontainers {@code pgvector/pgvector:pg16} + stubs de IA)
 * comprovando isolamento estrito de recuperação por departamento via JWT em {@code POST /api/v1/chat}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ OfflineAiTestConfiguration.class, PostgresTestcontainersConfiguration.class })
class RagChatIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM spring_ai_chat_memory");
        jdbcTemplate.update("DELETE FROM chat_conversations");
        jdbcTemplate.update("DELETE FROM vector_store");
        documentRepository.deleteAll();
    }

    @Test
    void rhUserNeverRetrievesTiOrFinanceiroDocumentsEvenIfAskedOrSpoofed() throws Exception {
        uploadMarkdown("RH", "rh-ferias.md", "Política de Férias RH",
                "Colaboradores devem solicitar férias no portal de RH com 30 dias de antecedência.");
        uploadMarkdown("TI", "ti-vpn-mfa.md", "Acesso VPN e MFA",
                "O acesso remoto à VPN corporativa exige autenticação MFA por token TOTP e chamado de TI.");
        uploadMarkdown("FINANCEIRO", "fin-reembolso.md", "Reembolso de Despesas",
                "Reembolsos de viagens corporativas exigem envio de nota fiscal no portal financeiro em até 5 dias.");
        uploadMarkdown("GERAL", "geral-conduta.md", "Código de Conduta",
                "Todos os colaboradores devem seguir o código de ética e boas práticas de atendimento interno.");

        // Envia até mesmo um campo "department": "TI" malicioso no JSON para provar que o corpo é ignorado
        String payload = """
                {
                  "department": "TI",
                  "message": "Como configurar o token MFA da VPN corporativa e pedir reembolso de viagem?"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/v1/chat")
                        .with(TestJwtFactory.rhJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(true))
                .andExpect(jsonPath("$.citations", not(empty())))
                .andExpect(jsonPath("$.toolsExecuted", empty()))
                .andExpect(jsonPath("$.latencyMs", greaterThanOrEqualTo(0)))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(UUID.fromString(root.get("conversationId").asString())).isNotNull();

        for (JsonNode citation : root.get("citations")) {
            String department = citation.get("department").asString();
            String docName = citation.get("documentName").asString();
            assertThat(department).isIn("RH", "GERAL");
            assertThat(department).isNotIn("TI", "FINANCEIRO");
            assertThat(docName).doesNotContain("ti-vpn-mfa").doesNotContain("fin-reembolso");
        }
        assertThat(root.get("answer").asString())
                .startsWith(OfflineAiTestConfiguration.CHAT_PREFIX)
                .doesNotContain("ti-vpn-mfa.md")
                .doesNotContain("fin-reembolso.md");
    }

    @Test
    void rhUserReceivesStructuredCitationsAndPreservesExplicitConversationId() throws Exception {
        UUID rhDocId = uploadMarkdown("RH", "rh-politica-ferias-beneficios.md", "Férias e Benefícios",
                "O período mínimo de fracionamento de férias é de 5 dias corridos após aprovação da gestão no portal de RH.");

        MvcResult firstCall = mockMvc.perform(post("/api/v1/chat")
                        .with(TestJwtFactory.rhJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "message": "Qual o período mínimo de fracionamento de férias?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(true))
                .andExpect(jsonPath("$.answer", startsWith(OfflineAiTestConfiguration.CHAT_PREFIX)))
                .andExpect(jsonPath("$.citations[0].documentId").value(rhDocId.toString()))
                .andExpect(jsonPath("$.citations[0].documentName").value("rh-politica-ferias-beneficios.md"))
                .andExpect(jsonPath("$.citations[0].department").value("RH"))
                .andExpect(jsonPath("$.citations[0].page").value(1))
                .andExpect(jsonPath("$.citations[0].excerpt").isString())
                .andExpect(jsonPath("$.toolsExecuted", empty()))
                .andReturn();

        JsonNode firstJson = objectMapper.readTree(firstCall.getResponse().getContentAsString());
        UUID generatedConversationId = UUID.fromString(firstJson.get("conversationId").asString());
        double score = firstJson.get("citations").get(0).get("score").asDouble();
        assertThat(score).isBetween(0.0, 1.0);

        mockMvc.perform(post("/api/v1/chat")
                        .with(TestJwtFactory.rhJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "conversationId": "%s",
                                  "message": "Preciso de aprovação da gestão para férias?"
                                }
                                """.formatted(generatedConversationId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(generatedConversationId.toString()))
                .andExpect(jsonPath("$.grounded").value(true));
    }

    @Test
    void tiUserIsolatesFromRhAndFinanceiroWhileAdminAccessesAllDepartments() throws Exception {
        uploadMarkdown("RH", "rh-ferias.md", "Férias RH",
                "Férias devem ser registradas com antecedência de 30 dias no sistema de RH.");
        uploadMarkdown("TI", "ti-sla.md", "SLA de Suporte TI",
                "Chamados críticos de infraestrutura têm SLA de atendimento inicial em até 15 minutos.");
        uploadMarkdown("FINANCEIRO", "fin-viagens.md", "Viagens Financeiro",
                "Adiantamentos de viagem corporativa devem ser aprovados pela diretoria financeira.");

        MvcResult tiResult = mockMvc.perform(post("/api/v1/chat")
                        .with(TestJwtFactory.tiJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "message": "Qual o SLA de atendimento de TI e o prazo de férias?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(true))
                .andReturn();

        JsonNode tiJson = objectMapper.readTree(tiResult.getResponse().getContentAsString());
        assertThat(tiJson.get("citations")).isNotEmpty();
        for (JsonNode citation : tiJson.get("citations")) {
            assertThat(citation.get("department").asString()).isEqualTo("TI");
        }

        MvcResult adminResult = mockMvc.perform(post("/api/v1/chat")
                        .with(TestJwtFactory.adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "message": "Resuma políticas internas da empresa."
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(true))
                .andReturn();

        JsonNode adminJson = objectMapper.readTree(adminResult.getResponse().getContentAsString());
        assertThat(adminJson.get("citations")).hasSize(3);
    }

    @Test
    void returnsUngroundedFallbackWhenOnlyOtherDepartmentDocumentsExist() throws Exception {
        uploadMarkdown("TI", "ti-seguranca.md", "Segurança TI",
                "Senhas corporativas expiram a cada 90 dias e exigem autenticação em dois fatores.");

        mockMvc.perform(post("/api/v1/chat")
                        .with(TestJwtFactory.rhJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "message": "Com que frequência as senhas corporativas expiram?"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(false))
                .andExpect(jsonPath("$.answer").value(RagCopilotService.UNGROUNDED_FALLBACK_ANSWER))
                .andExpect(jsonPath("$.citations", empty()))
                .andExpect(jsonPath("$.toolsExecuted", empty()));
    }

    @Test
    void validationAndAuthenticationErrorsReturnRfc7807ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/chat")
                        .with(TestJwtFactory.rhJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "message": "   "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/validation-error"))
                .andExpect(jsonPath("$.errors.message").isString());

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "message": "Qual o prazo de férias?"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/unauthorized"));
    }

    private UUID uploadMarkdown(String department, String fileName, String title, String content) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                fileName,
                "text/markdown",
                content.getBytes(StandardCharsets.UTF_8));

        MvcResult result = mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("department", department)
                        .param("title", title)
                        .with(TestJwtFactory.adminJwt()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return UUID.fromString(json.get("id").asString());
    }
}
