package dev.policypilot.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Testes unitários offline de {@link JwtAuthConverter}, {@link CurrentUser} e {@link CurrentUserService}.
 */
class JwtAuthConverterAndCurrentUserTest {

    private final JwtAuthConverter converter = new JwtAuthConverter();
    private final CurrentUserService currentUserService = new CurrentUserService();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtAuthConverterMapsKeycloakRealmRolesAndScopesToAuthorities() {
        Jwt jwt = Jwt.withTokenValue("mock-token")
                .header("alg", "RS256")
                .subject("user-123")
                .claim("preferred_username", "ana.rh")
                .claim("scope", "openid email profile")
                .claim("realm_access", Map.of(
                        "roles", List.of("default-roles-policypilot", "ROLE_DEPT_RH")))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        var authentication = converter.convert(jwt);

        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo("user-123");
        assertThat(authentication.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("SCOPE_openid", "SCOPE_email", "SCOPE_profile", "ROLE_DEPT_RH", "default-roles-policypilot");
    }

    @Test
    void jwtAuthConverterHandlesMissingOrMalformedRealmAccessGracefully() {
        Jwt jwtWithoutRealmAccess = Jwt.withTokenValue("mock-token")
                .header("alg", "RS256")
                .claim("preferred_username", "service-account")
                .claim("realm_access", "unexpected-string")
                .build();

        var authentication = converter.convert(jwtWithoutRealmAccess);

        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo("service-account");
        assertThat(authentication.getAuthorities()).isEmpty();
    }

    @Test
    void currentUserServiceResolvesDepartmentIsolationPerRole() {
        CurrentUser rhUser = resolveFor("sub-ana", "ana.rh@policypilot.local", List.of("ROLE_DEPT_RH"));
        assertThat(rhUser.userId()).isEqualTo("sub-ana");
        assertThat(rhUser.email()).isEqualTo("ana.rh@policypilot.local");
        assertThat(rhUser.isAdmin()).isFalse();
        assertThat(rhUser.allowedDepartments()).containsExactly("GERAL", "RH");
        assertThat(rhUser.canAccessDepartment("rh")).isTrue();
        assertThat(rhUser.canAccessDepartment("GERAL")).isTrue();
        assertThat(rhUser.canAccessDepartment("TI")).isFalse();

        CurrentUser tiUser = resolveFor("sub-bruno", "bruno.ti@policypilot.local", List.of("ROLE_DEPT_TI"));
        assertThat(tiUser.allowedDepartments()).containsExactly("GERAL", "TI");

        CurrentUser finUser = resolveFor("sub-carla", "carla.fin@policypilot.local", List.of("ROLE_DEPT_FINANCEIRO"));
        assertThat(finUser.allowedDepartments()).containsExactly("GERAL", "FINANCEIRO");

        CurrentUser multiDeptUser = resolveFor("sub-multi", "multi@policypilot.local",
                List.of("ROLE_DEPT_RH", "ROLE_DEPT_FINANCEIRO"));
        assertThat(multiDeptUser.allowedDepartments()).containsExactly("GERAL", "RH", "FINANCEIRO");

        CurrentUser basicUser = resolveFor("sub-basic", "basic@policypilot.local", List.of("default-roles-policypilot"));
        assertThat(basicUser.allowedDepartments()).containsExactly("GERAL");
    }

    @Test
    void adminUserGetsAllDepartmentsAndIsAdminTrue() {
        CurrentUser admin = resolveFor("sub-admin", "admin@policypilot.local", List.of("ROLE_ADMIN"));

        assertThat(admin.isAdmin()).isTrue();
        assertThat(admin.allowedDepartments()).containsExactly("GERAL", "RH", "TI", "FINANCEIRO");
        admin.requireDepartmentAccess("RH");
        admin.requireDepartmentAccess("TI");
        admin.requireDepartmentAccess("FINANCEIRO");
        admin.requireDepartmentAccess("GERAL");
    }

    @Test
    void requireDepartmentAccessThrowsDepartmentAccessDeniedWhenUnauthorized() {
        CurrentUser rhUser = new CurrentUser("sub-ana", "ana.rh@policypilot.local", Set.of("ROLE_DEPT_RH"), false);

        assertThatThrownBy(() -> rhUser.requireDepartmentAccess("TI"))
                .isInstanceOf(DepartmentAccessDeniedException.class)
                .hasMessage("Access denied to department 'TI'");
    }

    @Test
    void currentUserServiceRejectsMissingOrAnonymousContext() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(currentUserService::getCurrentUser)
                .isInstanceOf(InsufficientAuthenticationException.class);

        var anonymous = new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
        SecurityContextHolder.getContext().setAuthentication(anonymous);
        assertThatThrownBy(currentUserService::getCurrentUser)
                .isInstanceOf(InsufficientAuthenticationException.class);
    }

    private CurrentUser resolveFor(String subject, String email, List<String> realmRoles) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .claim("email", email)
                .claim("realm_access", Map.of("roles", realmRoles))
                .build();
        var auth = converter.convert(jwt);
        SecurityContextHolder.getContext().setAuthentication(auth);
        return currentUserService.getCurrentUser();
    }
}
