package dev.policypilot.config;

import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração do {@link TokenTextSplitter} usado para segmentar políticas PDF/Markdown
 * antes da geração de embeddings no {@code pgvector}.
 */
@Configuration(proxyBeanMethods = false)
public class IngestionConfig {

    @Bean
    public TokenTextSplitter tokenTextSplitter(
            @Value("${app.ingestion.chunk-size:500}") int chunkSize,
            @Value("${app.ingestion.min-chunk-size-chars:150}") int minChunkSizeChars,
            @Value("${app.ingestion.min-chunk-length-to-embed:5}") int minChunkLengthToEmbed,
            @Value("${app.ingestion.max-num-chunks:10000}") int maxNumChunks,
            @Value("${app.ingestion.keep-separator:true}") boolean keepSeparator) {
        return TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkSizeChars(minChunkSizeChars)
                .withMinChunkLengthToEmbed(minChunkLengthToEmbed)
                .withMaxNumChunks(maxNumChunks)
                .withKeepSeparator(keepSeparator)
                .build();
    }
}
