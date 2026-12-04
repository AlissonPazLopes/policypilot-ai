package dev.policypilot.common.api;

/**
 * Lançada quando um recurso solicitado não existe (mapeada para {@code 404 Not Found}).
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public static ResourceNotFoundException of(String resource, Object id) {
        return new ResourceNotFoundException("%s '%s' not found".formatted(resource, id));
    }
}
