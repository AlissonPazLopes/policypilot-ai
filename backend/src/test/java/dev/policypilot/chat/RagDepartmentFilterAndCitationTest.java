package dev.policypilot.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.filter.Filter;

import dev.policypilot.config.RagProperties;
import dev.policypilot.document.DocumentMetadataKeys;
import dev.policypilot.security.CurrentUser;
import dev.policypilot.security.SecurityRoles;

/**
 * Testes unitários para {@link RagDepartmentFilterBuilder}, {@link CitationMapper}
 * e {@link RagPromptBuilder}.
 */
class RagDepartmentFilterAndCitationTest {

    private final RagDepartmentFilterBuilder filterBuilder = new RagDepartmentFilterBuilder();
    private final RagPromptBuilder promptBuilder = new RagPromptBuilder();

    @Test
    void buildsInExpressionFromJwtDepartmentsForRhUser() {
        CurrentUser rhUser = new CurrentUser(
                "sub-ana-rh",
                "ana.rh@policypilot.local",
                Set.of(SecurityRoles.ROLE_DEPT_RH),
                false);

        Filter.Expression expression = filterBuilder.buildFor(rhUser);

        assertThat(expression.type()).isEqualTo(Filter.ExpressionType.IN);
        assertThat(expression.left()).isEqualTo(new Filter.Key(DocumentMetadataKeys.DEPARTMENT));
        Filter.Value right = (Filter.Value) expression.right();
        @SuppressWarnings("unchecked")
        List<Object> departments = (List<Object>) right.value();
        assertThat(departments).containsExactlyInAnyOrder("GERAL", "RH");
    }

    @Test
    void buildsInExpressionWithAllDepartmentsForAdmin() {
        CurrentUser admin = new CurrentUser(
                "sub-admin",
                "admin@policypilot.local",
                Set.of(SecurityRoles.ROLE_ADMIN),
                true);

        Filter.Expression expression = filterBuilder.buildFor(admin);
        Filter.Value right = (Filter.Value) expression.right();
        @SuppressWarnings("unchecked")
        List<Object> departments = (List<Object>) right.value();

        assertThat(departments).containsExactlyInAnyOrder("RH", "TI", "FINANCEIRO", "GERAL");
    }

    @Test
    void rejectsNullUserWhenBuildingFilter() {
        assertThatThrownBy(() -> filterBuilder.buildFor(null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void mapsCitationsNormalizingExcerptPageAndScore() {
        CitationMapper mapper = new CitationMapper(new RagProperties(5, 0.0, 50));
        UUID doc1 = UUID.randomUUID();
        UUID doc2 = UUID.randomUUID();

        Document first = Document.builder()
                .text("  Colaboradores   devem   solicitar   férias   no   portal   corporativo   com antecedência mínima de 30 dias corridos.  ")
                .metadata(Map.of(
                        DocumentMetadataKeys.DOCUMENT_ID, doc1.toString(),
                        DocumentMetadataKeys.DOCUMENT_NAME, "rh-ferias.pdf",
                        DocumentMetadataKeys.DEPARTMENT, "RH",
                        DocumentMetadataKeys.PAGE, 3))
                .score(0.87654321)
                .build();

        Document second = Document.builder()
                .text("Regra geral de conduta.")
                .metadata(Map.of(
                        DocumentMetadataKeys.DOCUMENT_ID, doc2.toString(),
                        DocumentMetadataKeys.DOCUMENT_NAME, "geral-conduta.md",
                        DocumentMetadataKeys.DEPARTMENT, "GERAL",
                        DocumentMetadataKeys.PAGE, "2",
                        "distance", 0.25))
                .build();

        Document invalid = Document.builder()
                .text("Sem UUID")
                .metadata(Map.of(DocumentMetadataKeys.DOCUMENT_ID, "not-a-uuid"))
                .build();

        List<CitationResponse> citations = mapper.toCitations(List.of(first, second, invalid));

        assertThat(citations).hasSize(2);
        assertThat(citations.get(0)).satisfies(c -> {
            assertThat(c.documentId()).isEqualTo(doc1);
            assertThat(c.documentName()).isEqualTo("rh-ferias.pdf");
            assertThat(c.department()).isEqualTo("RH");
            assertThat(c.page()).isEqualTo(3);
            assertThat(c.excerpt()).endsWith("...");
            assertThat(c.excerpt().length()).isLessThanOrEqualTo(50);
            assertThat(c.score()).isEqualTo(0.8765);
        });
        assertThat(citations.get(1)).satisfies(c -> {
            assertThat(c.documentId()).isEqualTo(doc2);
            assertThat(c.page()).isEqualTo(2);
            assertThat(c.excerpt()).isEqualTo("Regra geral de conduta.");
            assertThat(c.score()).isEqualTo(0.75);
        });
    }

    @Test
    void buildsDelimitedContextAndQuestionPrompt() {
        Document chunk = Document.builder()
                .text("Uso de MFA é obrigatório na VPN corporativa.")
                .metadata(Map.of(
                        DocumentMetadataKeys.DOCUMENT_NAME, "ti-vpn.md",
                        DocumentMetadataKeys.DEPARTMENT, "TI",
                        DocumentMetadataKeys.PAGE, 2))
                .build();

        String prompt = promptBuilder.buildUserPrompt("  Como conectar na VPN? ", List.of(chunk));

        assertThat(prompt)
                .contains("<context>")
                .contains("</context>")
                .contains("[Fonte 1 | ti-vpn.md | TI | p. 2]")
                .contains("Uso de MFA é obrigatório na VPN corporativa.")
                .contains("<question>")
                .contains("Como conectar na VPN?");
    }
}
