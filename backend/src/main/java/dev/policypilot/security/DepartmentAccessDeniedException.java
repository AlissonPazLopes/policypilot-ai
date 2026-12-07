package dev.policypilot.security;

import org.springframework.security.access.AccessDeniedException;

/**
 * Lançada quando um usuário autenticado tenta acessar ou modificar recursos de um
 * departamento fora do seu escopo autorizado ({@link CurrentUser#allowedDepartments()}).
 * Mapeada para {@code 403 Forbidden} no {@code GlobalExceptionHandler}.
 */
public class DepartmentAccessDeniedException extends AccessDeniedException {

    public DepartmentAccessDeniedException(String department) {
        super("Access denied to department '%s'".formatted(department));
    }
}
