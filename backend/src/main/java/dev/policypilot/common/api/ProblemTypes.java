package dev.policypilot.common.api;

import java.net.URI;

/**
 * Catálogo dos {@code type} URIs usados nas respostas RFC 7807 ({@code ProblemDetail}).
 */
public final class ProblemTypes {

    public static final String BASE_URI = "https://policypilot.dev/errors/";

    public static final URI VALIDATION_ERROR = URI.create(BASE_URI + "validation-error");
    public static final URI MALFORMED_REQUEST = URI.create(BASE_URI + "malformed-request");
    public static final URI UNAUTHORIZED = URI.create(BASE_URI + "unauthorized");
    public static final URI FORBIDDEN = URI.create(BASE_URI + "forbidden");
    public static final URI RESOURCE_NOT_FOUND = URI.create(BASE_URI + "resource-not-found");
    public static final URI CONFLICT = URI.create(BASE_URI + "conflict");
    public static final URI INTERNAL_ERROR = URI.create(BASE_URI + "internal-error");

    private ProblemTypes() {
    }

    /**
     * Gera um {@code type} URI a partir de um slug (ex.: {@code method-not-allowed}).
     */
    public static URI of(String slug) {
        return URI.create(BASE_URI + slug);
    }
}
