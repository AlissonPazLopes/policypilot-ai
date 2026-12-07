package dev.policypilot.support;

import java.util.List;
import java.util.Map;

import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

import dev.policypilot.security.JwtAuthConverter;
import dev.policypilot.security.SecurityRoles;

/**
 * Fábrica utilitária de {@link JwtRequestPostProcessor} espelhando a estrutura real de claims
 * do realm {@code policypilot} no Keycloak ({@code sub}, {@code email}, {@code realm_access.roles}).
 */
public final class TestJwtFactory {

    private static final JwtAuthConverter CONVERTER = new JwtAuthConverter();

    private TestJwtFactory() {
    }

    public static JwtRequestPostProcessor adminJwt() {
        return jwtFor("sub-admin", "admin@policypilot.local", "admin", SecurityRoles.ROLE_ADMIN);
    }

    public static JwtRequestPostProcessor rhJwt() {
        return jwtFor("sub-ana-rh", "ana.rh@policypilot.local", "ana.rh", SecurityRoles.ROLE_DEPT_RH);
    }

    public static JwtRequestPostProcessor tiJwt() {
        return jwtFor("sub-bruno-ti", "bruno.ti@policypilot.local", "bruno.ti", SecurityRoles.ROLE_DEPT_TI);
    }

    public static JwtRequestPostProcessor finJwt() {
        return jwtFor("sub-carla-fin", "carla.fin@policypilot.local", "carla.fin", SecurityRoles.ROLE_DEPT_FINANCEIRO);
    }

    public static JwtRequestPostProcessor jwtFor(String subject, String email, String username, String... roles) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt
                        .subject(subject)
                        .claim("email", email)
                        .claim("preferred_username", username)
                        .claim("realm_access", Map.of("roles", List.of(roles))))
                .authorities(CONVERTER::extractAuthorities);
    }
}
