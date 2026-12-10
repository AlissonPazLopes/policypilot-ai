package dev.policypilot.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.test.util.ReflectionTestUtils;

import dev.policypilot.common.api.InvalidRequestException;
import dev.policypilot.config.IngestionConfig;

/**
 * Testes unitários offline de {@link DocumentIngestionService} e {@link DocumentContentExtractor}
 * exercitando PDFBox 3, Tika Markdown e metadados enriquecidos sem rede.
 */
@ExtendWith(MockitoExtension.class)
class DocumentIngestionServiceTest {

    @Mock
    private VectorStore vectorStore;

    private DocumentIngestionService ingestionService;

    @BeforeEach
    void setUp() {
        TokenTextSplitter splitter = new IngestionConfig().tokenTextSplitter(500, 150, 5, 10000, true);
        ingestionService = new DocumentIngestionService(new DocumentContentExtractor(), splitter, vectorStore);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ingestsTwoPagePdfAndEnrichesMetadataPerPage() throws IOException {
        UUID docId = UUID.randomUUID();
        KnowledgeDocument doc = new KnowledgeDocument(
                "Manual Corporativo VPN",
                "ti-manual-vpn.pdf",
                "application/pdf",
                DocumentDepartment.TI,
                "c".repeat(64),
                0,
                DocumentStatus.PENDING,
                "bruno.ti@policypilot.local",
                Instant.parse("2026-12-10T12:00:00Z"));
        ReflectionTestUtils.setField(doc, "id", docId);

        byte[] pdfBytes = createTwoPagePdf(
                "Page one policy: always use hardware MFA for corporate VPN access.",
                "Page two SLA: critical incidents must be acknowledged within 15 minutes.");

        int chunkCount = ingestionService.ingest(doc, pdfBytes);

        assertThat(chunkCount).isEqualTo(2);

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());

        List<Document> stored = captor.getValue();
        assertThat(stored).hasSize(2);
        assertThat(stored.get(0).getMetadata())
                .containsEntry(DocumentMetadataKeys.DOCUMENT_ID, docId.toString())
                .containsEntry(DocumentMetadataKeys.DOCUMENT_NAME, "ti-manual-vpn.pdf")
                .containsEntry(DocumentMetadataKeys.TITLE, "Manual Corporativo VPN")
                .containsEntry(DocumentMetadataKeys.DEPARTMENT, "TI")
                .containsEntry(DocumentMetadataKeys.PAGE, 1);
        assertThat(stored.get(1).getMetadata())
                .containsEntry(DocumentMetadataKeys.DOCUMENT_ID, docId.toString())
                .containsEntry(DocumentMetadataKeys.DEPARTMENT, "TI")
                .containsEntry(DocumentMetadataKeys.PAGE, 2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ingestsMarkdownViaTikaWithDefaultPageOneMetadata() {
        UUID docId = UUID.randomUUID();
        KnowledgeDocument doc = new KnowledgeDocument(
                "Política de Férias",
                "rh-ferias.md",
                "text/markdown",
                DocumentDepartment.RH,
                "d".repeat(64),
                0,
                DocumentStatus.PENDING,
                "ana.rh@policypilot.local",
                Instant.parse("2026-12-10T12:00:00Z"));
        ReflectionTestUtils.setField(doc, "id", docId);

        byte[] markdown = """
                # Política de Férias
                Solicitações devem ocorrer com no mínimo 30 dias de antecedência no portal de RH.
                """.getBytes(StandardCharsets.UTF_8);

        int chunkCount = ingestionService.ingest(doc, markdown);

        assertThat(chunkCount).isGreaterThanOrEqualTo(1);

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());

        Document firstChunk = captor.getValue().getFirst();
        assertThat(firstChunk.getText()).contains("30 dias");
        assertThat(firstChunk.getMetadata())
                .containsEntry(DocumentMetadataKeys.DOCUMENT_ID, docId.toString())
                .containsEntry(DocumentMetadataKeys.DOCUMENT_NAME, "rh-ferias.md")
                .containsEntry(DocumentMetadataKeys.TITLE, "Política de Férias")
                .containsEntry(DocumentMetadataKeys.DEPARTMENT, "RH")
                .containsEntry(DocumentMetadataKeys.PAGE, 1);
    }

    @Test
    void rejectsWhitespaceOnlyMarkdownAndCorruptedPdf() {
        KnowledgeDocument mdDoc = new KnowledgeDocument(
                "Vazio", "vazio.md", "text/markdown", DocumentDepartment.RH, "e".repeat(64),
                0, DocumentStatus.PENDING, "ana.rh@policypilot.local", Instant.now());
        ReflectionTestUtils.setField(mdDoc, "id", UUID.randomUUID());

        assertThatThrownBy(() -> ingestionService.ingest(mdDoc, "   \n\t  ".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("contains no extractable text");

        KnowledgeDocument pdfDoc = new KnowledgeDocument(
                "Corrompido", "bad.pdf", "application/pdf", DocumentDepartment.TI, "f".repeat(64),
                0, DocumentStatus.PENDING, "bruno.ti@policypilot.local", Instant.now());
        ReflectionTestUtils.setField(pdfDoc, "id", UUID.randomUUID());

        assertThatThrownBy(() -> ingestionService.ingest(pdfDoc, "not-a-pdf-content".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("could not be parsed");

        verifyNoInteractions(vectorStore);
    }

    @Test
    void deletesVectorsUsingDocumentIdFilterExpression() {
        UUID docId = UUID.randomUUID();

        ingestionService.deleteVectors(docId);

        verify(vectorStore).delete(any(Filter.Expression.class));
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
