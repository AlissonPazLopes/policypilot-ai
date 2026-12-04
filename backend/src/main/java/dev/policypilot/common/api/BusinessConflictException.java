package dev.policypilot.common.api;

/**
 * Lançada quando uma operação viola uma regra de negócio/estado atual
 * (ex.: transição inválida de status de chamado). Mapeada para {@code 409 Conflict}.
 */
public class BusinessConflictException extends RuntimeException {

    public BusinessConflictException(String message) {
        super(message);
    }
}
