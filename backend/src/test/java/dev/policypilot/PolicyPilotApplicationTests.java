package dev.policypilot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import dev.policypilot.support.OfflineAiTestConfiguration;
import dev.policypilot.support.OfflineAiTestConfiguration.StubChatModel;
import dev.policypilot.support.OfflineAiTestConfiguration.StubEmbeddingModel;
import dev.policypilot.support.PostgresTestcontainersConfiguration;
import dev.policypilot.support.TestJwtFactory;

/**
 * Teste de contexto completo executado 100% offline (sem {@code GEMINI_API_KEY}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ OfflineAiTestConfiguration.class, PostgresTestcontainersConfiguration.class })
class PolicyPilotApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoadsWithOfflineAiStubsOnly() {
        assertThat(context.getBean(ChatModel.class)).isInstanceOf(StubChatModel.class);
        assertThat(context.getBean(EmbeddingModel.class)).isInstanceOf(StubEmbeddingModel.class);
        assertThat(context.getBeanNamesForType(ChatModel.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(EmbeddingModel.class)).hasSize(1);
    }

    @Test
    void chatClientUsesDeterministicStubWithoutNetwork() {
        ChatClient chatClient = context.getBean(ChatClient.Builder.class).build();

        String answer = chatClient.prompt().user("ping").call().content();

        assertThat(answer).isEqualTo(OfflineAiTestConfiguration.CHAT_PREFIX + "ping");
    }

    @Test
    void embeddingStubProducesNormalizedVectorsWithGeminiDimensions() {
        EmbeddingModel embeddingModel = context.getBean(EmbeddingModel.class);

        float[] first = embeddingModel.embed("Política de férias");
        float[] second = embeddingModel.embed("Política de férias");

        assertThat(first).hasSize(OfflineAiTestConfiguration.DIMENSIONS).containsExactly(second);
        double norm = 0;
        for (float v : first) {
            norm += v * v;
        }
        assertThat(Math.sqrt(norm)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-5));
    }

    @Test
    void actuatorHealthReportsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void unauthenticatedApiRouteReturns401ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/unauthorized"))
                .andExpect(jsonPath("$.instance").value("/api/v1/does-not-exist"))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void unknownAuthenticatedRouteReturns404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist")
                        .with(TestJwtFactory.rhJwt())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/not-found"))
                .andExpect(jsonPath("$.instance").value("/api/v1/does-not-exist"))
                .andExpect(jsonPath("$.timestamp").isString());
    }
}
