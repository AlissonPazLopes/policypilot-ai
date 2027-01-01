package dev.policypilot.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * Propriedades de recuperação semântica, memória de conversa e formatação de citações do copiloto RAG.
 */
@ConfigurationProperties(prefix = "app.rag")
public record RagProperties(
        int topK,
        double similarityThreshold,
        int maxExcerptLength,
        int memoryMaxMessages) {

    public static final int DEFAULT_TOP_K = 5;
    public static final double DEFAULT_SIMILARITY_THRESHOLD = 0.68;
    public static final int DEFAULT_MAX_EXCERPT_LENGTH = 280;
    public static final int DEFAULT_MEMORY_MAX_MESSAGES = 20;

    @ConstructorBinding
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
        if (memoryMaxMessages < 2) {
            memoryMaxMessages = DEFAULT_MEMORY_MAX_MESSAGES;
        }
    }

    public RagProperties(int topK, double similarityThreshold, int maxExcerptLength) {
        this(topK, similarityThreshold, maxExcerptLength, DEFAULT_MEMORY_MAX_MESSAGES);
    }
}
