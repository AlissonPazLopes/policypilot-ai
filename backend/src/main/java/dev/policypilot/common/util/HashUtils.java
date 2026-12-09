package dev.policypilot.common.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Utilitários criptográficos para cálculo determinístico de hashes.
 */
public final class HashUtils {

    private HashUtils() {
    }

    /**
     * Calcula o digest {@code SHA-256} em hexadecimal minúsculo (64 caracteres).
     */
    public static String sha256Hex(byte[] content) {
        Objects.requireNonNull(content, "content must not be null");
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available in JVM", ex);
        }
    }
}
