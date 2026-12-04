package dev.policypilot.support;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Stubs determinísticos de {@link ChatModel} e {@link EmbeddingModel} para testes offline.
 *
 * <p>Nenhuma chamada de rede é realizada: o chat ecoa a última mensagem do usuário e o
 * embedding gera um vetor normalizado de {@value #DIMENSIONS} dimensões derivado do texto
 * (mesma dimensão do {@code text-embedding-004}), permitindo asserts reprodutíveis.</p>
 */
@TestConfiguration(proxyBeanMethods = false)
public class OfflineAiTestConfiguration {

    public static final int DIMENSIONS = 768;
    public static final String CHAT_PREFIX = "[offline-stub] ";

    @Bean
    public ChatModel chatModel() {
        return new StubChatModel();
    }

    @Bean
    public EmbeddingModel embeddingModel() {
        return new StubEmbeddingModel();
    }

    public static final class StubChatModel implements ChatModel {

        @Override
        public ChatResponse call(Prompt prompt) {
            String userText = prompt.getUserMessage() != null ? prompt.getUserMessage().getText() : "";
            return new ChatResponse(List.of(new Generation(new AssistantMessage(CHAT_PREFIX + userText))));
        }
    }

    public static final class StubEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<String> inputs = request.getInstructions();
            List<Embedding> embeddings = IntStream.range(0, inputs.size())
                    .mapToObj(i -> new Embedding(vectorFor(inputs.get(i)), i))
                    .toList();
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return vectorFor(document.getText());
        }

        @Override
        public int dimensions() {
            return DIMENSIONS;
        }

        static float[] vectorFor(String text) {
            float[] vector = new float[DIMENSIONS];
            byte[] bytes = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
            for (int i = 0; i < bytes.length; i++) {
                vector[(bytes[i] & 0xFF) * 31 % DIMENSIONS] += 1f;
            }
            double norm = 0;
            for (float v : vector) {
                norm += v * v;
            }
            if (norm == 0) {
                vector[0] = 1f;
                return vector;
            }
            float inv = (float) (1.0 / Math.sqrt(norm));
            for (int i = 0; i < vector.length; i++) {
                vector[i] *= inv;
            }
            return vector;
        }
    }
}
