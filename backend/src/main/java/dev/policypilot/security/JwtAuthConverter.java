package dev.policypilot.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Converte um {@link Jwt} emitido pelo Keycloak em {@link JwtAuthenticationToken},
 * mapeando as roles do claim aninhado {@code realm_access.roles} para {@link GrantedAuthority}.
 */
@Component
public class JwtAuthConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    static final String REALM_ACCESS_CLAIM = "realm_access";
    static final String ROLES_KEY = "roles";
    static final String PREFERRED_USERNAME_CLAIM = "preferred_username";

    private final JwtGrantedAuthoritiesConverter scopeAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        return new JwtAuthenticationToken(jwt, extractAuthorities(jwt), resolvePrincipalName(jwt));
    }

    /**
     * Combina os scopes OAuth2 padrão com as roles de {@code realm_access.roles}.
     */
    public Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();

        Collection<GrantedAuthority> scopeAuthorities = scopeAuthoritiesConverter.convert(jwt);
        if (scopeAuthorities != null) {
            authorities.addAll(scopeAuthorities);
        }

        for (String role : extractRealmRoles(jwt)) {
            authorities.add(new SimpleGrantedAuthority(role));
        }

        return Set.copyOf(authorities);
    }

    /**
     * Extrai de forma segura os nomes das roles contidas em {@code realm_access.roles}.
     */
    public static Set<String> extractRealmRoles(Jwt jwt) {
        if (jwt == null) {
            return Set.of();
        }
        Object realmAccessObj = jwt.getClaim(REALM_ACCESS_CLAIM);
        if (!(realmAccessObj instanceof Map<?, ?> realmAccess)) {
            return Set.of();
        }
        Object rolesObj = realmAccess.get(ROLES_KEY);
        if (!(rolesObj instanceof Collection<?> rawRoles)) {
            return Set.of();
        }
        Set<String> roles = new LinkedHashSet<>();
        for (Object item : rawRoles) {
            if (item instanceof String role && StringUtils.hasText(role)) {
                roles.add(role.trim());
            }
        }
        return Set.copyOf(roles);
    }

    private static String resolvePrincipalName(Jwt jwt) {
        if (StringUtils.hasText(jwt.getSubject())) {
            return jwt.getSubject();
        }
        String preferredUsername = jwt.getClaimAsString(PREFERRED_USERNAME_CLAIM);
        return StringUtils.hasText(preferredUsername) ? preferredUsername : "unknown";
    }
}
