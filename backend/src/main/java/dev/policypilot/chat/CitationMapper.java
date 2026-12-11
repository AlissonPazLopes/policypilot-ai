package dev.policypilot.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import dev.policypilot.config.RagProperties;
import dev.policypilot.document.DocumentMetadataKeys;

/**
 * Converte os chunks retornados pelo {@code VectorStore} em objetos {@link CitationResponse}
 * normalizando trechos, páginas e scores.
 */
@Component
public class CitationMapper {

    private static final Logger log = LoggerFactory.getLogger(CitationMapper.class);
    private static final String ELLIPSIS = "...";

    private final RagProperties ragProperties;

    public CitationMapper(RagProperties ragProperties) {
        this.ragProperties = ragProperties;
    }

    public List<CitationResponse> toCitations(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return List.of();
        }
        List<CitationResponse> citations = new ArrayList<>(documents.size());
        for (Document document : documents) {
            if (document == null) {
                continue;
            }
            Map<String, Object> metadata = document.getMetadata();
            UUID documentId = parseDocumentId(metadata);
            if (documentId == null) {
                log.warn("Skipping vector chunk {} without valid documentId metadata", document.getId());
                continue;
            }
            String documentName = stringMeta(metadata, DocumentMetadataKeys.DOCUMENT_NAME, "unknown");
            String department = stringMeta(metadata, DocumentMetadataKeys.DEPARTMENT, "GERAL");
            int page = parsePage(metadata);
            String excerpt = formatExcerpt(document.getText());
            double score = resolveScore(document, metadata);

            citations.add(new CitationResponse(
                    documentId,
                    documentName,
                    department,
                    page,
                    excerpt,
                    score));
        }
        return List.copyOf(citations);
    }

    private String formatExcerpt(String rawText) {
        if (!StringUtils.hasText(rawText)) {
            return "";
        }
        String normalized = rawText.trim().replaceAll("\\s+", " ");
        int maxLength = ragProperties.maxExcerptLength();
        if (normalized.length() <= maxLength) {
            return normalized;
        }
        return normalized.substring(0, maxLength - ELLIPSIS.length()).trim() + ELLIPSIS;
    }

    private static UUID parseDocumentId(Map<String, Object> metadata) {
        if (metadata == null) {
            return null;
        }
        Object raw = metadata.get(DocumentMetadataKeys.DOCUMENT_ID);
        if (raw instanceof UUID uuid) {
            return uuid;
        }
        if (raw == null) {
            return null;
        }
        String text = String.valueOf(raw).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String stringMeta(Map<String, Object> metadata, String key, String fallback) {
        if (metadata == null) {
            return fallback;
        }
        Object raw = metadata.get(key);
        if (raw == null) {
            return fallback;
        }
        String value = String.valueOf(raw).trim();
        return value.isEmpty() ? fallback : value;
    }

    private static int parsePage(Map<String, Object> metadata) {
        if (metadata == null) {
            return 1;
        }
        Object raw = metadata.get(DocumentMetadataKeys.PAGE);
        if (raw instanceof Number number) {
            return Math.max(1, number.intValue());
        }
        if (raw instanceof String text && StringUtils.hasText(text)) {
            try {
                return Math.max(1, Integer.parseInt(text.trim()));
            } catch (NumberFormatException ignored) {
                return 1;
            }
        }
        return 1;
    }

    private static double resolveScore(Document document, Map<String, Object> metadata) {
        Double rawScore = document.getScore();
        if (rawScore != null && !Double.isNaN(rawScore)) {
            return roundScore(clamp(rawScore));
        }
        if (metadata != null) {
            Object distanceObj = metadata.get("distance");
            Double parsed = toDouble(distanceObj);
            if (parsed != null) {
                return roundScore(clamp(1.0 - parsed));
            }
        }
        return 0.0;
    }

    private static Double toDouble(Object raw) {
        if (raw instanceof Number number) {
            double value = number.doubleValue();
            return Double.isNaN(value) ? null : value;
        }
        if (raw instanceof String text && StringUtils.hasText(text)) {
            try {
                double value = Double.parseDouble(text.trim());
                return Double.isNaN(value) ? null : value;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static double roundScore(double value) {
        return Math.round(value * 10_000.0) / 10_000.0;
    }
}
