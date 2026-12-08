package dev.policypilot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Configuração do SpringDoc OpenAPI / Swagger UI com esquemas {@code BearerAuth}
 * e {@code KeycloakOAuth2} (Authorization Code + PKCE).
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "BearerAuth";
    public static final String OAUTH2_SCHEME = "KeycloakOAuth2";

    @Bean
    public OpenAPI policyPilotOpenAPI(
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuerUri) {
        String normalizedIssuer = issuerUri.endsWith("/")
                ? issuerUri.substring(0, issuerUri.length() - 1)
                : issuerUri;

        return new OpenAPI()
                .info(new Info()
                        .title("PolicyPilot AI API")
                        .version("v1")
                        .description("Enterprise Knowledge & Helpdesk Copilot REST API "
                                + "(RAG isolado por departamento, chamados de suporte, Tool Calling e auditoria de IA).")
                        .contact(new Contact()
                                .name("PolicyPilot AI")
                                .url("https://github.com/AlissonPazLopes/policypilot-ai")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT emitido pelo Keycloak (Authorization: Bearer <token>)"))
                        .addSecuritySchemes(OAUTH2_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.OAUTH2)
                                .description("Fluxo Authorization Code + PKCE contra o realm policypilot no Keycloak")
                                .flows(new OAuthFlows()
                                        .authorizationCode(new OAuthFlow()
                                                .authorizationUrl(normalizedIssuer + "/protocol/openid-connect/auth")
                                                .tokenUrl(normalizedIssuer + "/protocol/openid-connect/token")
                                                .scopes(new Scopes()
                                                        .addString("openid", "OpenID Connect scope")
                                                        .addString("profile", "User profile claims")
                                                        .addString("email", "Corporate email claim"))))))
                .addSecurityItem(new SecurityRequirement()
                        .addList(BEARER_AUTH_SCHEME)
                        .addList(OAUTH2_SCHEME));
    }
}
