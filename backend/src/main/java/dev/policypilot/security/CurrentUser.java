package dev.policypilot.security;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import org.springframework.util.StringUtils;

/**
 * Representação imutável do usuário autenticado extraída exclusivamente do JWT validado no servidor.
 *
 * @param userId  identificador do usuário no IdP ({@code sub})
 * @param email   e-mail corporativo resolvido do token
 * @param roles   roles de negócio atribuídas ao usuário ({@code ROLE_*})
 * @param isAdmin indica se o usuário possui {@code ROLE_ADMIN}
 */
public record CurrentUser(
        String userId,
        String email,
        Set<String> roles,
        boolean isAdmin) {

    public CurrentUser {
        if (!StringUtils.hasText(userId)) {
            throw new IllegalArgumentException("userId must not be blank");
        }
        userId = userId.trim();
        email = StringUtils.hasText(email) ? email.trim() : userId;
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        isAdmin = isAdmin || roles.contains(SecurityRoles.ROLE_ADMIN);
    }

    /**
     * Resolve os códigos de departamento autorizados para este usuário.
     *
     * <p>Todo colaborador autenticado tem acesso a {@code GERAL}; administradores acessam
     * todos os departamentos; demais roles liberam seus respectivos departamentos.</p>
     */
    public Set<String> allowedDepartments() {
        if (isAdmin) {
            return Collections.unmodifiableSet(new LinkedHashSet<>(SecurityRoles.ALL_DEPARTMENTS));
        }
        Set<String> departments = new LinkedHashSet<>();
        departments.add(SecurityRoles.DEPT_GERAL);
        if (roles.contains(SecurityRoles.ROLE_DEPT_RH)) {
            departments.add(SecurityRoles.DEPT_RH);
        }
        if (roles.contains(SecurityRoles.ROLE_DEPT_TI)) {
            departments.add(SecurityRoles.DEPT_TI);
        }
        if (roles.contains(SecurityRoles.ROLE_DEPT_FINANCEIRO)) {
            departments.add(SecurityRoles.DEPT_FINANCEIRO);
        }
        return Collections.unmodifiableSet(departments);
    }

    /**
     * Verifica se o departamento informado pertence ao escopo autorizado do usuário.
     */
    public boolean canAccessDepartment(String department) {
        if (!StringUtils.hasText(department)) {
            return false;
        }
        String normalized = department.trim().toUpperCase(Locale.ROOT);
        return allowedDepartments().contains(normalized);
    }

    /**
     * Garante que o usuário tem permissão para o departamento informado, lançando
     * {@link DepartmentAccessDeniedException} ({@code 403 Forbidden}) caso contrário.
     */
    public void requireDepartmentAccess(String department) {
        Objects.requireNonNull(department, "department must not be null");
        if (!canAccessDepartment(department)) {
            throw new DepartmentAccessDeniedException(department.trim().toUpperCase(Locale.ROOT));
        }
    }
}
