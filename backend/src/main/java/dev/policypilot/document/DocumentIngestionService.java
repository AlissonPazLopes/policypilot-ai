package dev.policypilot.document;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import dev.policypilot.common.api.InvalidRequestException;

/**
 * Pipeline de ingestão vetorial: extrai texto de PDF/Markdown, segmenta em chunks via
 * {@link TokenTextSplitter}, enriquece metadados e persiste/remove vetores no {@link VectorStore}.
 */
@Service
public class DocumentIngestionService {

    private final DocumentContentExtractor extractor;
    private final TokenTextSplitter tokenTextSplitter;
    private final VectorStore vectorStore;

    public DocumentIngestionService(
            DocumentContentExtractor extractor,
            TokenTextSplitter tokenTextSplitter,
            VectorStore vectorStore) {
        this.extractor = extractor;
        this.tokenTextSplitter = tokenTextSplitter;
        this.vectorStore = vectorStore;
    }

    /**
     * Extrai, segmenta e indexa os chunks do documento no {@code pgvector}, retornando a
     * quantidade de chunks armazenados.
     */
    public int ingest(KnowledgeDocument document, byte[] bytes) {
        List<Document> extracted = extractor.extract(bytes, document.getFileName());
        List<Document> nonEmptyDocs = extracted == null
                ? List.of()
                : extracted.stream()
                        .filter(doc -> doc != null && StringUtils.hasText(doc.getText()))
                        .toList();

        if (nonEmptyDocs.isEmpty()) {
            throw new InvalidRequestException("file", "contains no extractable text");
        }

        List<Document> splitChunks = tokenTextSplitter.apply(nonEmptyDocs);
        List<Document> enrichedChunks = new ArrayList<>();

        for (Document chunk : splitChunks) {
            if (chunk == null || !StringUtils.hasText(chunk.getText())) {
                continue;
            }
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put(DocumentMetadataKeys.DOCUMENT_ID, document.getId().toString());
            metadata.put(DocumentMetadataKeys.DOCUMENT_NAME, document.getFileName());
            metadata.put(DocumentMetadataKeys.TITLE, document.getTitle());
            metadata.put(DocumentMetadataKeys.DEPARTMENT, document.getDepartment().name());
            metadata.put(DocumentMetadataKeys.PAGE, resolvePage(chunk.getMetadata()));
            enrichedChunks.add(new Document(chunk.getText().trim(), metadata));
        }

        if (enrichedChunks.isEmpty()) {
            throw new InvalidRequestException("file", "contains no extractable text");
        }

        vectorStore.add(enrichedChunks);
        return enrichedChunks.size();
    }

    /**
     * Remove do {@code pgvector} todos os chunks associados ao {@code documentId} informado.
     */
    public void deleteVectors(UUID documentId) {
        vectorStore.delete(new FilterExpressionBuilder()
                .eq(DocumentMetadataKeys.DOCUMENT_ID, documentId.toString())
                .build());
    }

    private static int resolvePage(Map<String, Object> sourceMetadata) {
        if (sourceMetadata == null) {
            return 1;
        }
        Object rawPage = sourceMetadata.get(PagePdfDocumentReader.METADATA_START_PAGE_NUMBER);
        if (rawPage instanceof Number number) {
            int value = number.intValue();
            return value >= 1 ? value : 1;
        }
        if (rawPage instanceof String text && StringUtils.hasText(text)) {
            try {
                int value = Integer.parseInt(text.trim());
                return value >= 1 ? value : 1;
            } catch (NumberFormatException ignored) {
                return 1;
            }
        }
        return 1;
    }
}
