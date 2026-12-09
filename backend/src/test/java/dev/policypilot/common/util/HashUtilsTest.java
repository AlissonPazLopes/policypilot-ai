package dev.policypilot.common.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Testes unitários offline de {@link HashUtils}.
 */
class HashUtilsTest {

    @Test
    void computesExpectedSha256HexForEmptyAndTextPayloads() {
        assertThat(HashUtils.sha256Hex(new byte[0]))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");

        String first = HashUtils.sha256Hex("Política de Férias — 30 dias".getBytes(StandardCharsets.UTF_8));
        String second = HashUtils.sha256Hex("Política de Férias — 30 dias".getBytes(StandardCharsets.UTF_8));

        assertThat(first)
                .hasSize(64)
                .matches("^[0-9a-f]{64}$")
                .isEqualTo(second);
    }

    @Test
    void rejectsNullContent() {
        assertThatThrownBy(() -> HashUtils.sha256Hex(null))
                .isInstanceOf(NullPointerException.class);
    }
}
