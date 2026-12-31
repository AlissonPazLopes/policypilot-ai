package dev.policypilot.chat;

import java.util.List;
import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import dev.policypilot.document.DocumentMetadataKeys;

/**
 * Monta o prompt de usuário delimitando os trechos recuperados em {@code <context>...</context>}
 * para mitigar injeção indireta de prompt e preservar rastreabilidade das fontes.
 */
@Component
public class RagPromptBuilder {

    public String buildUserPrompt(String userQuestion, List<Document> retrievedDocuments) {
        StringBuilder context = new StringBuilder();
        if (retrievedDocuments != null) {
            int index = 1;
            for (Document doc : retrievedDocuments) {
                if (doc == null || !StringUtils.hasText(doc.getText())) {
                    continue;
                }
                Map<String, Object> metadata = doc.getMetadata();
                String docName = stringMeta(metadata, DocumentMetadataKeys.DOCUMENT_NAME, "documento");
                String department = stringMeta(metadata, DocumentMetadataKeys.DEPARTMENT, "GERAL");
                int page = pageMeta(metadata);

                context.append("[Fonte ")
                        .append(index++)
                        .append(" | ")
                        .append(docName)
                        .append(" | ")
                        .append(department)
                        .append(" | p. ")
                        .append(page)
                        .append("]\n")
                        .append(PromptInjectionGuard.sanitizeContextText(doc.getText()))
                        .append("\n\n");
            }
        }

        return """
                <context>
                %s</context>

                <question>
                %s
                </question>

                Responda à pergunta usando apenas as informações do bloco <context>.
                """.formatted(context.toString(), userQuestion == null ? "" : userQuestion.trim());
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

    private static int pageMeta(Map<String, Object> metadata) {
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
}
