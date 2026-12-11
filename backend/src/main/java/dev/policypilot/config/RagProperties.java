package dev.policypilot.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades de recuperação semântica e formatação de citações do copiloto RAG.
 */
@ConfigurationProperties(prefix = "app.rag")
public record RagProperties(
        int topK,
        double similarityThreshold,
        int maxExcerptLength) {

    public static final int DEFAULT_TOP_K = 5;
    public static final double DEFAULT_SIMILARITY_THRESHOLD = 0.0;
    public static final int DEFAULT_MAX_EXCERPT_LENGTH = 280;

    public RagProperties {
        if (topK <= 0) {
            topK = DEFAULT_TOP_K;
        }
        if (Double.isNaN(similarityThreshold) || similarityThreshold < 0.0 || similarityThreshold > 1.0) {
            similarityThreshold = DEFAULT_SIMILARITY_THRESHOLD;
        }
        if (maxExcerptLength < 40) {
            maxExcerptLength = DEFAULT_MAX_EXCERPT_LENGTH;
        }
    }
}
