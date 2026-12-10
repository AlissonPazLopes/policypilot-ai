package dev.policypilot.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import dev.policypilot.common.api.BusinessConflictException;
import dev.policypilot.common.api.InvalidRequestException;
import dev.policypilot.common.api.ResourceNotFoundException;
import dev.policypilot.common.util.HashUtils;
import dev.policypilot.security.CurrentUser;
import dev.policypilot.security.CurrentUserService;
import dev.policypilot.security.DepartmentAccessDeniedException;
import dev.policypilot.security.SecurityRoles;

/**
 * Testes unitários offline (Mockito) das validações, RBAC e deduplicação SHA-256 em {@link DocumentService}.
 */
@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-09T12:00:00Z");

    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private DocumentIngestionService documentIngestionService;

    @Mock
    private CurrentUserService currentUserService;

    private DocumentService documentService;

    private final CurrentUser rhUser = new CurrentUser(
            "sub-ana",
            "ana.rh@policypilot.local",
            Set.of(SecurityRoles.ROLE_DEPT_RH),
            false);

    @BeforeEach
    void setUp() {
        documentService = new DocumentService(
                documentRepository,
                documentIngestionService,
                currentUserService,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void uploadsValidMarkdownAndInfersTitleWhenOmitted() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);
        byte[] content = "# Política de Férias\nAntecedência mínima de 30 dias.".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rh-politica-ferias.md",
                "application/octet-stream",
                content);

        when(documentRepository.findBySha256Hash(HashUtils.sha256Hex(content))).thenReturn(Optional.empty());
        when(documentRepository.saveAndFlush(any(KnowledgeDocument.class))).thenAnswer(inv -> {
            KnowledgeDocument doc = inv.getArgument(0);
            ReflectionTestUtils.setField(doc, "id", UUID.fromString("b19d2b2e-7b21-4a7d-9b34-21f7b0a5e911"));
            return doc;
        });
        when(documentIngestionService.ingest(any(KnowledgeDocument.class), any(byte[].class))).thenReturn(3);
        when(documentRepository.save(any(KnowledgeDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        DocumentUploadResult result = documentService.upload(file, "rh", null);

        assertThat(result.created()).isTrue();
        assertThat(result.document().duplicate()).isFalse();
        assertThat(result.document().title()).isEqualTo("rh-politica-ferias");
        assertThat(result.document().department()).isEqualTo(DocumentDepartment.RH);
        assertThat(result.document().status()).isEqualTo(DocumentStatus.INDEXED);
        assertThat(result.document().chunkCount()).isEqualTo(3);
        assertThat(result.document().uploadedBy()).isEqualTo("ana.rh@policypilot.local");
        assertThat(result.document().createdAt()).isEqualTo(FIXED_NOW);
        assertThat(result.document().sha256Hash()).hasSize(64);
        verify(documentIngestionService).ingest(any(KnowledgeDocument.class), any(byte[].class));
    }

    @Test
    void uploadsValidPdfWithExplicitTitle() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);
        byte[] pdfBytes = "%PDF-1.4\nPolítica Geral".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "C:\\fakepath\\codigo-conduta.PDF",
                "application/pdf",
                pdfBytes);

        when(documentRepository.findBySha256Hash(HashUtils.sha256Hex(pdfBytes))).thenReturn(Optional.empty());
        when(documentRepository.saveAndFlush(any(KnowledgeDocument.class))).thenAnswer(inv -> {
            KnowledgeDocument doc = inv.getArgument(0);
            ReflectionTestUtils.setField(doc, "id", UUID.randomUUID());
            return doc;
        });
        when(documentIngestionService.ingest(any(KnowledgeDocument.class), any(byte[].class))).thenReturn(2);
        when(documentRepository.save(any(KnowledgeDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        DocumentUploadResult result = documentService.upload(file, "GERAL", "  Código de Conduta  ");

        assertThat(result.created()).isTrue();
        assertThat(result.document().fileName()).isEqualTo("codigo-conduta.PDF");
        assertThat(result.document().title()).isEqualTo("Código de Conduta");
        assertThat(result.document().department()).isEqualTo(DocumentDepartment.GERAL);
        assertThat(result.document().status()).isEqualTo(DocumentStatus.INDEXED);
        assertThat(result.document().chunkCount()).isEqualTo(2);
    }

    @Test
    void returnsExistingDocumentAsDuplicateWithoutSavingWhenSha256AlreadyExists() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);
        byte[] content = "conteúdo idêntico".getBytes(StandardCharsets.UTF_8);
        String hash = HashUtils.sha256Hex(content);
        MockMultipartFile file = new MockMultipartFile("file", "dup.md", "text/markdown", content);

        KnowledgeDocument existing = new KnowledgeDocument(
                "Política Original",
                "original.md",
                "text/markdown",
                DocumentDepartment.RH,
                hash,
                14,
                DocumentStatus.INDEXED,
                "ana.rh@policypilot.local",
                FIXED_NOW.minusSeconds(60));
        UUID existingId = UUID.randomUUID();
        ReflectionTestUtils.setField(existing, "id", existingId);

        when(documentRepository.findBySha256Hash(hash)).thenReturn(Optional.of(existing));

        DocumentUploadResult result = documentService.upload(file, "RH", "Outro título");

        assertThat(result.created()).isFalse();
        assertThat(result.document().duplicate()).isTrue();
        assertThat(result.document().id()).isEqualTo(existingId);
        assertThat(result.document().title()).isEqualTo("Política Original");
        assertThat(result.document().status()).isEqualTo(DocumentStatus.INDEXED);
        verify(documentRepository, never()).save(any());
        verify(documentIngestionService, never()).ingest(any(), any());
    }

    @Test
    void rejectsCrossDepartmentDuplicateToPreventMetadataLeakage() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);
        byte[] content = "segredo restrito".getBytes(StandardCharsets.UTF_8);
        String hash = HashUtils.sha256Hex(content);
        MockMultipartFile file = new MockMultipartFile("file", "segredo.md", "text/markdown", content);

        KnowledgeDocument tiDocument = new KnowledgeDocument(
                "Manual VPN TI",
                "ti-vpn.md",
                "text/markdown",
                DocumentDepartment.TI,
                hash,
                5,
                DocumentStatus.INDEXED,
                "bruno.ti@policypilot.local",
                FIXED_NOW);
        when(documentRepository.findBySha256Hash(hash)).thenReturn(Optional.of(tiDocument));

        assertThatThrownBy(() -> documentService.upload(file, "RH", null))
                .isInstanceOf(BusinessConflictException.class);
        verify(documentRepository, never()).save(any());
    }

    @Test
    void rejectsInvalidFilesAndUnsupportedDepartment() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);

        MockMultipartFile emptyFile = new MockMultipartFile("file", "vazio.md", "text/markdown", new byte[0]);
        assertThatThrownBy(() -> documentService.upload(emptyFile, "RH", null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("file");

        MockMultipartFile invalidExt = new MockMultipartFile("file", "script.exe", "application/octet-stream", "abc".getBytes());
        assertThatThrownBy(() -> documentService.upload(invalidExt, "RH", null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining(".pdf or .md");

        MultipartFile oversizedFile = mock(MultipartFile.class);
        when(oversizedFile.isEmpty()).thenReturn(false);
        when(oversizedFile.getSize()).thenReturn(DocumentService.MAX_FILE_SIZE_BYTES + 1);
        assertThatThrownBy(() -> documentService.upload(oversizedFile, "RH", null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("10MB");

        MockMultipartFile validMd = new MockMultipartFile("file", "ok.md", "text/markdown", "conteudo".getBytes());
        assertThatThrownBy(() -> documentService.upload(validMd, "MARKETING", null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("department");
    }

    @Test
    void enforcesDepartmentAuthorizationOnUploadListGetAndDelete() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);
        MockMultipartFile validMd = new MockMultipartFile("file", "ti.md", "text/markdown", "conteudo".getBytes());

        assertThatThrownBy(() -> documentService.upload(validMd, "TI", null))
                .isInstanceOf(DepartmentAccessDeniedException.class);

        assertThatThrownBy(() -> documentService.list("TI", 0, 20))
                .isInstanceOf(DepartmentAccessDeniedException.class);

        UUID tiDocId = UUID.randomUUID();
        KnowledgeDocument tiDoc = new KnowledgeDocument(
                "TI", "ti.md", "text/markdown", DocumentDepartment.TI, "a".repeat(64),
                0, DocumentStatus.PENDING, "bruno.ti@policypilot.local", FIXED_NOW);
        when(documentRepository.findById(tiDocId)).thenReturn(Optional.of(tiDoc));

        assertThatThrownBy(() -> documentService.getById(tiDocId))
                .isInstanceOf(DepartmentAccessDeniedException.class);

        assertThatThrownBy(() -> documentService.delete(tiDocId))
                .isInstanceOf(DepartmentAccessDeniedException.class);
        verify(documentIngestionService, never()).deleteVectors(any());
        verify(documentRepository, never()).delete(any());
    }

    @Test
    void deletesVectorsAndCatalogEntryWhenAuthorized() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);
        UUID rhDocId = UUID.randomUUID();
        KnowledgeDocument rhDoc = new KnowledgeDocument(
                "RH", "rh.md", "text/markdown", DocumentDepartment.RH, "b".repeat(64),
                3, DocumentStatus.INDEXED, "ana.rh@policypilot.local", FIXED_NOW);
        ReflectionTestUtils.setField(rhDoc, "id", rhDocId);
        when(documentRepository.findById(rhDocId)).thenReturn(Optional.of(rhDoc));

        documentService.delete(rhDocId);

        verify(documentIngestionService).deleteVectors(rhDocId);
        verify(documentRepository).delete(rhDoc);
    }

    @Test
    void throwsResourceNotFoundWhenDocumentDoesNotExist() {
        when(currentUserService.getCurrentUser()).thenReturn(rhUser);
        UUID missingId = UUID.randomUUID();
        when(documentRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> documentService.getById(missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
