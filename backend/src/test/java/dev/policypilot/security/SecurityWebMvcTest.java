package dev.policypilot.security;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import dev.policypilot.common.api.GlobalExceptionHandler;
import dev.policypilot.config.ClockConfig;
import dev.policypilot.support.TestJwtFactory;

/**
 * Testes {@link WebMvcTest} offline cobrindo {@code 401}, {@code 403} e {@code 200}
 * por role e departamento com {@code SecurityMockMvcRequestPostProcessors.jwt()}.
 */
@WebMvcTest(controllers = { AuthController.class, SecurityWebMvcTest.SecurityProbeController.class })
@Import({
        SecurityConfig.class,
        JwtAuthConverter.class,
        CurrentUserService.class,
        GlobalExceptionHandler.class,
        ClockConfig.class,
        SecurityWebMvcTest.StubJwtDecoderConfig.class,
        SecurityWebMvcTest.SecurityProbeController.class
})
@ActiveProfiles("test")
class SecurityWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedRequestToApiReturns401ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/unauthorized"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Full authentication is required to access this resource"))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/me"))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void malformedBearerTokenReturns401InvalidTokenProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer malformed.jwt.token")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Invalid or expired Bearer token"));
    }

    @Test
    void meEndpointResolvesDepartmentsForRhUser() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").with(TestJwtFactory.rhJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("sub-ana-rh"))
                .andExpect(jsonPath("$.email").value("ana.rh@policypilot.local"))
                .andExpect(jsonPath("$.isAdmin").value(false))
                .andExpect(jsonPath("$.roles", contains("ROLE_DEPT_RH")))
                .andExpect(jsonPath("$.allowedDepartments", contains("GERAL", "RH")));
    }

    @Test
    void meEndpointResolvesDepartmentsForTiAndFinUsers() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").with(TestJwtFactory.tiJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("bruno.ti@policypilot.local"))
                .andExpect(jsonPath("$.isAdmin").value(false))
                .andExpect(jsonPath("$.allowedDepartments", contains("GERAL", "TI")));

        mockMvc.perform(get("/api/v1/auth/me").with(TestJwtFactory.finJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("carla.fin@policypilot.local"))
                .andExpect(jsonPath("$.isAdmin").value(false))
                .andExpect(jsonPath("$.allowedDepartments", contains("GERAL", "FINANCEIRO")));
    }

    @Test
    void meEndpointResolvesAllDepartmentsForAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").with(TestJwtFactory.adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("sub-admin"))
                .andExpect(jsonPath("$.email").value("admin@policypilot.local"))
                .andExpect(jsonPath("$.isAdmin").value(true))
                .andExpect(jsonPath("$.roles", contains("ROLE_ADMIN")))
                .andExpect(jsonPath("$.allowedDepartments", containsInAnyOrder("GERAL", "RH", "TI", "FINANCEIRO")));
    }

    @Test
    void auditEndpointRejectsAnonymousWith401AndNonAdminRolesWith403() throws Exception {
        mockMvc.perform(get("/api/v1/audit/probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/unauthorized"));

        for (var nonAdminJwt : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                TestJwtFactory.rhJwt(), TestJwtFactory.tiJwt(), TestJwtFactory.finJwt()
        }) {
            mockMvc.perform(get("/api/v1/audit/probe").with(nonAdminJwt))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/forbidden"))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("You do not have permission to access this resource"))
                    .andExpect(jsonPath("$.instance").value("/api/v1/audit/probe"))
                    .andExpect(jsonPath("$.timestamp").isString());
        }
    }

    @Test
    void auditEndpointAllowsRoleAdminWith200() throws Exception {
        mockMvc.perform(get("/api/v1/audit/probe").with(TestJwtFactory.adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("audit-ok"));
    }

    @Test
    void departmentIsolationAllowsAuthorizedDepartmentsAndReturns403ForCrossDepartmentAccess() throws Exception {
        // RH acessa GERAL e RH (200), mas é bloqueado em TI e FINANCEIRO (403)
        mockMvc.perform(get("/api/v1/departments/GERAL/probe").with(TestJwtFactory.rhJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.department").value("GERAL"));

        mockMvc.perform(get("/api/v1/departments/RH/probe").with(TestJwtFactory.rhJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.department").value("RH"));

        mockMvc.perform(get("/api/v1/departments/TI/probe").with(TestJwtFactory.rhJwt()))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/forbidden"))
                .andExpect(jsonPath("$.detail").value("Access denied to department 'TI'"));

        mockMvc.perform(get("/api/v1/departments/FINANCEIRO/probe").with(TestJwtFactory.rhJwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Access denied to department 'FINANCEIRO'"));

        // ADMIN acessa qualquer departamento (200)
        mockMvc.perform(get("/api/v1/departments/TI/probe").with(TestJwtFactory.adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.department").value("TI"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StubJwtDecoderConfig {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> {
                throw new BadJwtException("Simulated offline invalid token");
            };
        }
    }

    @RestController
    static class SecurityProbeController {

        private final CurrentUserService currentUserService;

        SecurityProbeController(CurrentUserService currentUserService) {
            this.currentUserService = currentUserService;
        }

        @GetMapping("/api/v1/audit/probe")
        Map<String, String> auditProbe() {
            return Map.of("status", "audit-ok");
        }

        @GetMapping("/api/v1/departments/{department}/probe")
        Map<String, String> departmentProbe(@PathVariable String department) {
            currentUserService.getCurrentUser().requireDepartmentAccess(department);
            return Map.of("department", department);
        }
    }
}
