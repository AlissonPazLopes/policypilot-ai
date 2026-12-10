package dev.policypilot.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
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

import dev.policypilot.support.OfflineAiTestConfiguration;
import dev.policypilot.support.PostgresTestcontainersConfiguration;
import dev.policypilot.support.TestJwtFactory;

/**
 * Testes de integração offline com Testcontainers ({@code pgvector/pgvector:pg16}) +
 * {@code StubEmbeddingModel} validando gravação, metadados, filtro por departamento,
 * idempotência e deleção em cascata no {@code vector_store}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ OfflineAiTestConfiguration.class, PostgresTestcontainersConfiguration.class })
class DocumentIngestionPgVectorIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private VectorStore vectorStore;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM vector_store");
        documentRepository.deleteAll();
    }

    @Test
    void ingestsMarkdownAndMultiPagePdfIntoPgVectorAndCascadesDelete() throws Exception {
        byte[] rhMarkdown = """
                # Política de Férias
                Colaboradores devem solicitar férias no portal com pelo menos 30 dias de antecedência.
                """.getBytes(StandardCharsets.UTF_8);

        MockMultipartFile rhFile = new MockMultipartFile(
                "file",
                "rh-ferias.md",
                "text/markdown",
                rhMarkdown);

        MvcResult rhResult = mockMvc.perform(multipart("/api/v1/documents")
                        .file(rhFile)
                        .param("department", "RH")
                        .param("title", "Política de Férias")
                        .with(TestJwtFactory.rhJwt()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INDEXED"))
                .andExpect(jsonPath("$.chunkCount", greaterThan(0)))
                .andReturn();

        String rhDocId = extractJsonField(rhResult, "\"id\":\"");
        int rhChunkCount = countVectorsForDocument(rhDocId);
        assertThat(rhChunkCount).isGreaterThanOrEqualTo(1);

        // Upload de PDF real com 2 páginas no departamento TI
        byte[] tiPdf = createTwoPagePdf(
                "VPN Access Policy: multi-factor authentication token is mandatory for remote connections.",
                "Support SLA Policy: critical infrastructure incidents are answered within 15 minutes.");

        MockMultipartFile tiFile = new MockMultipartFile(
                "file",
                "ti-vpn-sla.pdf",
                "application/pdf",
                tiPdf);

        MvcResult tiResult = mockMvc.perform(multipart("/api/v1/documents")
                        .file(tiFile)
                        .param("department", "TI")
                        .param("title", "Manual VPN e SLA")
                        .with(TestJwtFactory.tiJwt()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INDEXED"))
                .andExpect(jsonPath("$.chunkCount").value(2))
                .andReturn();

        String tiDocId = extractJsonField(tiResult, "\"id\":\"");
        assertThat(countVectorsForDocument(tiDocId)).isEqualTo(2);

        // Valida metadados ricos e embedding não nulo diretamente no vector_store
        List<Map<String, Object>> tiRows = jdbcTemplate.queryForList("""
                SELECT metadata->>'documentName' AS doc_name,
                       metadata->>'title'        AS title,
                       metadata->>'department'   AS department,
                       (metadata->>'page')::int  AS page,
                       embedding IS NOT NULL     AS has_embedding
                FROM vector_store
                WHERE metadata->>'documentId' = ?
                ORDER BY (metadata->>'page')::int ASC
                """, tiDocId);

        assertThat(tiRows).hasSize(2);
        assertThat(tiRows.get(0))
                .containsEntry("doc_name", "ti-vpn-sla.pdf")
                .containsEntry("title", "Manual VPN e SLA")
                .containsEntry("department", "TI")
                .containsEntry("page", 1)
                .containsEntry("has_embedding", true);
        assertThat(tiRows.get(1))
                .containsEntry("page", 2)
                .containsEntry("has_embedding", true);

        // Busca vetorial filtrada por departamento RH não retorna chunks de TI
        List<Document> rhMatches = vectorStore.similaritySearch(SearchRequest.builder()
                .query("solicitar férias com antecedência")
                .topK(5)
                .filterExpression("department == 'RH'")
                .build());

        assertThat(rhMatches).isNotEmpty();
        assertThat(rhMatches).allSatisfy(match ->
                assertThat(match.getMetadata()).containsEntry(DocumentMetadataKeys.DEPARTMENT, "RH"));

        // Reenvio idêntico retorna 200 OK e não duplica vetores no pgvector
        int totalVectorsBeforeDuplicate = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM vector_store", Integer.class);
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(rhFile)
                        .param("department", "RH")
                        .with(TestJwtFactory.rhJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));

        int totalVectorsAfterDuplicate = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM vector_store", Integer.class);
        assertThat(totalVectorsAfterDuplicate).isEqualTo(totalVectorsBeforeDuplicate);

        // Deleção em cascata remove todos os vetores do documento TI mantendo os de RH
        mockMvc.perform(delete("/api/v1/documents/{id}", tiDocId).with(TestJwtFactory.tiJwt()))
                .andExpect(status().isNoContent());

        assertThat(countVectorsForDocument(tiDocId)).isZero();
        assertThat(countVectorsForDocument(rhDocId)).isEqualTo(rhChunkCount);
    }

    @Test
    void rollsBackCatalogRecordWhenPdfParsingFails() throws Exception {
        MockMultipartFile corruptedPdf = new MockMultipartFile(
                "file",
                "corrupted.pdf",
                "application/pdf",
                "invalid-pdf-bytes".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/documents")
                        .file(corruptedPdf)
                        .param("department", "TI")
                        .with(TestJwtFactory.tiJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/validation-error"))
                .andExpect(jsonPath("$.errors.file").value("could not be parsed as a valid PDF or Markdown document"));

        assertThat(documentRepository.count()).isZero();
        Integer vectors = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM vector_store", Integer.class);
        assertThat(vectors).isZero();
    }

    private int countVectorsForDocument(String documentId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM vector_store WHERE metadata->>'documentId' = ?",
                Integer.class,
                documentId);
        return count != null ? count : 0;
    }

    private static String extractJsonField(MvcResult result, String prefix) throws Exception {
        String json = result.getResponse().getContentAsString();
        int start = json.indexOf(prefix) + prefix.length();
        int end = json.indexOf('"', start);
        return json.substring(start, end);
    }

    private static byte[] createTwoPagePdf(String page1Text, String page2Text) throws IOException {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String text : List.of(page1Text, page2Text)) {
                PDPage page = new PDPage();
                pdf.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(pdf, page)) {
                    stream.beginText();
                    stream.setFont(font, 12);
                    stream.newLineAtOffset(50, 700);
                    stream.showText(text);
                    stream.endText();
                }
            }
            pdf.save(out);
            return out.toByteArray();
        }
    }
}
