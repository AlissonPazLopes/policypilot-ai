package dev.policypilot.security;

import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Resolve o {@link CurrentUser} a partir do contexto de segurança atual do Spring Security.
 *
 * <p>Nunca confia em {@code userId} ou {@code department} enviados em payloads HTTP:
 * todas as permissões derivam exclusivamente do token validado no servidor.</p>
 */
@Service
public class CurrentUserService {

    private static final String EMAIL_CLAIM = "email";
    private static final String PREFERRED_USERNAME_CLAIM = "preferred_username";
    private static final String ROLE_PREFIX = "ROLE_";

    /**
     * Obtém o {@link CurrentUser} autenticado na thread/requisição atual.
     *
     * @throws InsufficientAuthenticationException caso não haja usuário autenticado
     */
    public CurrentUser getCurrentUser() {
        return fromAuthentication(SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * Converte um {@link Authentication} validado em {@link CurrentUser}.
     */
    public CurrentUser fromAuthentication(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new InsufficientAuthenticationException("Full authentication is required to access this resource");
        }

        Jwt jwt = extractJwt(authentication);
        String userId = resolveUserId(authentication, jwt);
        String email = resolveEmail(authentication, jwt, userId);
        Set<String> roles = resolveRoles(authentication, jwt);
        boolean isAdmin = roles.contains(SecurityRoles.ROLE_ADMIN);

        return new CurrentUser(userId, email, roles, isAdmin);
    }

    private static Jwt extractJwt(Authentication authentication) {
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt;
        }
        if (authentication.getCredentials() instanceof Jwt jwt) {
            return jwt;
        }
        return null;
    }

    private static String resolveUserId(Authentication authentication, Jwt jwt) {
        if (jwt != null && StringUtils.hasText(jwt.getSubject())) {
            return jwt.getSubject().trim();
        }
        if (StringUtils.hasText(authentication.getName())) {
            return authentication.getName().trim();
        }
        throw new InsufficientAuthenticationException("Authenticated token does not contain a valid subject");
    }

    private static String resolveEmail(Authentication authentication, Jwt jwt, String fallbackUserId) {
        if (jwt != null) {
            String email = jwt.getClaimAsString(EMAIL_CLAIM);
            if (StringUtils.hasText(email)) {
                return email.trim();
            }
            String preferredUsername = jwt.getClaimAsString(PREFERRED_USERNAME_CLAIM);
            if (StringUtils.hasText(preferredUsername)) {
                return preferredUsername.trim();
            }
        }
        return StringUtils.hasText(authentication.getName()) ? authentication.getName().trim() : fallbackUserId;
    }

    private static Set<String> resolveRoles(Authentication authentication, Jwt jwt) {
        Set<String> roles = new LinkedHashSet<>();

        if (authentication.getAuthorities() != null) {
            for (GrantedAuthority authority : authentication.getAuthorities()) {
                String name = authority.getAuthority();
                if (StringUtils.hasText(name) && name.startsWith(ROLE_PREFIX)) {
                    roles.add(name.trim());
                }
            }
        }

        if (jwt != null) {
            for (String realmRole : JwtAuthConverter.extractRealmRoles(jwt)) {
                if (realmRole.startsWith(ROLE_PREFIX)) {
                    roles.add(realmRole);
                }
            }
        }

        return Set.copyOf(roles);
    }
}
