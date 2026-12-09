package dev.policypilot.common.api;

import java.util.Objects;

/**
 * Lançada quando um parâmetro ou arquivo da requisição falha em validação de domínio
 * (ex.: extensão não suportada, tamanho acima do limite ou código de departamento inválido).
 * Mapeada para {@code 400 Bad Request} em RFC 7807 ({@code ProblemDetail}) com mapa {@code errors}.
 */
public class InvalidRequestException extends RuntimeException {

    private final String field;
    private final String reason;

    public InvalidRequestException(String field, String reason) {
        super("Field '%s' %s".formatted(
                Objects.requireNonNull(field, "field must not be null"),
                Objects.requireNonNull(reason, "reason must not be null")));
        this.field = field;
        this.reason = reason;
    }

    public String getField() {
        return field;
    }

    public String getReason() {
        return reason;
    }
}
