package dev.policypilot.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.http.HttpHeaders;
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
 * Testes de integração ponta a ponta do catálogo de documentos contra {@code pgvector/pgvector:pg16}
 * (Testcontainers) validando persistência JPA, deduplicação {@code SHA-256} e isolamento por JWT.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ OfflineAiTestConfiguration.class, PostgresTestcontainersConfiguration.class })
class DocumentCatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanCatalog() {
        jdbcTemplate.update("DELETE FROM vector_store");
        documentRepository.deleteAll();
    }

    @Test
    void uploadCreatesDocumentAndSecondIdenticalUploadReturns200DuplicateWithoutDuplicatingRow() throws Exception {
        byte[] content = "# Política de Férias\nSolicitar com 30 dias de antecedência.".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rh-politica-ferias.md",
                "text/markdown",
                content);

        MvcResult createdResult = mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("department", "RH")
                        .param("title", "Política de Férias")
                        .with(TestJwtFactory.rhJwt()))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("/api/v1/documents/")))
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.title").value("Política de Férias"))
                .andExpect(jsonPath("$.fileName").value("rh-politica-ferias.md"))
                .andExpect(jsonPath("$.department").value("RH"))
                .andExpect(jsonPath("$.sha256Hash").value(org.hamcrest.Matchers.matchesPattern("^[0-9a-f]{64}$")))
                .andExpect(jsonPath("$.chunkCount", org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.status").value("INDEXED"))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.uploadedBy").value("ana.rh@policypilot.local"))
                .andExpect(jsonPath("$.createdAt").isString())
                .andReturn();

        assertThat(documentRepository.count()).isEqualTo(1);
        String createdLocation = createdResult.getResponse().getHeader(HttpHeaders.LOCATION);
        String createdId = createdLocation.substring(createdLocation.lastIndexOf('/') + 1);

        // Reenvio idêntico deve retornar 200 OK com duplicate=true e mesmo ID
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("department", "RH")
                        .param("title", "Outro Título Ignorado")
                        .with(TestJwtFactory.rhJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdId))
                .andExpect(jsonPath("$.title").value("Política de Férias"))
                .andExpect(jsonPath("$.duplicate").value(true));

        assertThat(documentRepository.count()).isEqualTo(1);
    }

    @Test
    void uploadValidatesExtensionDepartmentAuthorizationAndAuthentication() throws Exception {
        MockMultipartFile txtFile = new MockMultipartFile("file", "notas.txt", "text/plain", "texto".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(txtFile)
                        .param("department", "RH")
                        .with(TestJwtFactory.rhJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/validation-error"))
                .andExpect(jsonPath("$.errors.file").value("must have .pdf or .md extension"));

        MockMultipartFile mdFile = new MockMultipartFile("file", "ok.md", "text/markdown", "# Ok".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(mdFile)
                        .param("department", "MARKETING")
                        .with(TestJwtFactory.adminJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/validation-error"))
                .andExpect(jsonPath("$.errors.department").value("Invalid department code"));

        // Usuário RH tentando subir em TI -> 403
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(mdFile)
                        .param("department", "TI")
                        .with(TestJwtFactory.rhJwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/forbidden"))
                .andExpect(jsonPath("$.detail").value("Access denied to department 'TI'"));

        // Sem JWT -> 401
        mockMvc.perform(multipart("/api/v1/documents")
                        .file(mdFile)
                        .param("department", "RH"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/unauthorized"));
    }

    @Test
    void listGetAndDeleteEnforceDepartmentIsolationAndPagination() throws Exception {
        UUID rhDocId = uploadAsAdmin("rh-ferias.md", "RH", "Política RH", "Conteúdo RH");
        UUID tiDocId = uploadAsAdmin("ti-vpn.md", "TI", "Manual TI", "Conteúdo TI");
        UUID geralDocId = uploadAsAdmin("codigo-conduta.md", "GERAL", "Código de Conduta", "Conteúdo Geral");

        // Ana (RH) enxerga apenas RH + GERAL
        mockMvc.perform(get("/api/v1/documents").with(TestJwtFactory.rhJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].department", hasItem("RH")))
                .andExpect(jsonPath("$.content[*].department", hasItem("GERAL")));

        // Bruno (TI) enxerga apenas TI + GERAL
        mockMvc.perform(get("/api/v1/documents").with(TestJwtFactory.tiJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].department", hasItem("TI")))
                .andExpect(jsonPath("$.content[*].department", hasItem("GERAL")));

        // Ana filtrando departamento TI -> 403
        mockMvc.perform(get("/api/v1/documents").param("department", "TI").with(TestJwtFactory.rhJwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Access denied to department 'TI'"));

        // Admin enxerga todos os 3 (e paginação funciona)
        mockMvc.perform(get("/api/v1/documents")
                        .param("page", "0")
                        .param("size", "2")
                        .with(TestJwtFactory.adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)));

        // Leitura por ID respeita escopo e retorna 404 para UUID inexistente
        mockMvc.perform(get("/api/v1/documents/{id}", rhDocId).with(TestJwtFactory.rhJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(rhDocId.toString()))
                .andExpect(jsonPath("$.duplicate").value(false));

        mockMvc.perform(get("/api/v1/documents/{id}", geralDocId).with(TestJwtFactory.tiJwt()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/documents/{id}", tiDocId).with(TestJwtFactory.rhJwt()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/documents/{id}", UUID.randomUUID()).with(TestJwtFactory.adminJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/resource-not-found"));

        // Exclusão: RH bloqueada em TI (403); TI remove seu documento (204) e depois recebe 404
        mockMvc.perform(delete("/api/v1/documents/{id}", tiDocId).with(TestJwtFactory.rhJwt()))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/documents/{id}", tiDocId).with(TestJwtFactory.tiJwt()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/documents/{id}", tiDocId).with(TestJwtFactory.adminJwt()))
                .andExpect(status().isNotFound());
    }

    private UUID uploadAsAdmin(String fileName, String department, String title, String body) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                fileName,
                "text/markdown",
                body.getBytes(StandardCharsets.UTF_8));
        MvcResult result = mockMvc.perform(multipart("/api/v1/documents")
                        .file(file)
                        .param("department", department)
                        .param("title", title)
                        .with(TestJwtFactory.adminJwt()))
                .andExpect(status().isCreated())
                .andReturn();
        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
    }
}
