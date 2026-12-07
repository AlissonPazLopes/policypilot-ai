package dev.policypilot.security;

import java.util.Set;

/**
 * DTO imutável retornando a identidade e os departamentos autorizados do usuário autenticado.
 */
public record UserProfileResponse(
        String userId,
        String email,
        boolean isAdmin,
        Set<String> roles,
        Set<String> allowedDepartments) {

    public static UserProfileResponse from(CurrentUser currentUser) {
        return new UserProfileResponse(
                currentUser.userId(),
                currentUser.email(),
                currentUser.isAdmin(),
                currentUser.roles(),
                currentUser.allowedDepartments());
    }
}
