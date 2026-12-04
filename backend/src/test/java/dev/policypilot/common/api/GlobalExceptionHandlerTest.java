package dev.policypilot.common.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Testes unitários (offline) do contrato RFC 7807 produzido pelo {@link GlobalExceptionHandler}.
 */
class GlobalExceptionHandlerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-03T14:00:00Z");

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        mockMvc = MockMvcBuilders.standaloneSetup(new FakeController())
                .setControllerAdvice(new GlobalExceptionHandler(fixedClock))
                .build();
    }

    @Test
    void invalidBodyReturns400WithFieldErrorsMap() throws Exception {
        mockMvc.perform(post("/fake/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "", "department": "MARKETING"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/validation-error"))
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("One or more fields are invalid"))
                .andExpect(jsonPath("$.instance").value("/fake/items"))
                .andExpect(jsonPath("$.timestamp").value("2026-12-03T14:00:00Z"))
                .andExpect(jsonPath("$.errors.title").value("must not be blank"))
                .andExpect(jsonPath("$.errors.department").value("Invalid department code"));
    }

    @Test
    void singleInvalidFieldProducesDescriptiveDetail() throws Exception {
        mockMvc.perform(post("/fake/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Política de Férias", "department": "MARKETING"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Field 'department' Invalid department code"))
                .andExpect(jsonPath("$.errors.department").value("Invalid department code"))
                .andExpect(jsonPath("$.errors.title").doesNotExist());
    }

    @Test
    void malformedJsonReturns400MalformedRequestWithoutLeakingParserDetails() throws Exception {
        mockMvc.perform(post("/fake/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/malformed-request"))
                .andExpect(jsonPath("$.detail").value("Request body is missing or could not be parsed"))
                .andExpect(jsonPath("$.timestamp").value("2026-12-03T14:00:00Z"));
    }

    @Test
    void invalidRequestParamReturns400ValidationError() throws Exception {
        mockMvc.perform(get("/fake/items").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/validation-error"))
                .andExpect(jsonPath("$.errors.size").value("must be less than or equal to 100"));
    }

    @Test
    void constraintViolationReturns400ValidationError() throws Exception {
        mockMvc.perform(post("/fake/constraint"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/validation-error"))
                .andExpect(jsonPath("$.errors.title").value("must not be blank"));
    }

    @Test
    void resourceNotFoundReturns404() throws Exception {
        mockMvc.perform(get("/fake/items/42"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/resource-not-found"))
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Item '42' not found"))
                .andExpect(jsonPath("$.instance").value("/fake/items/42"));
    }

    @Test
    void businessConflictReturns409() throws Exception {
        mockMvc.perform(post("/fake/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/conflict"))
                .andExpect(jsonPath("$.detail").value("Invalid transition CLOSED -> OPEN"));
    }

    @Test
    void unsupportedMethodReturns405WithDerivedType() throws Exception {
        mockMvc.perform(delete("/fake/items"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/method-not-allowed"))
                .andExpect(jsonPath("$.timestamp").value("2026-12-03T14:00:00Z"));
    }

    @Test
    void unexpectedExceptionReturns500WithoutLeakingInternals() throws Exception {
        mockMvc.perform(get("/fake/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value("https://policypilot.dev/errors/internal-error"))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.detail", not(containsString("secret"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    // ------------------------------------------------------------------
    // Controller fictício usado apenas para exercitar o handler
    // ------------------------------------------------------------------

    record FakeItemRequest(
            @NotBlank String title,
            @NotNull @Pattern(regexp = "RH|TI|FINANCEIRO|GERAL", message = "Invalid department code") String department) {
    }

    @RestController
    @RequestMapping("/fake")
    static class FakeController {

        private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        @PostMapping("/items")
        FakeItemRequest create(@Valid @RequestBody FakeItemRequest request) {
            return request;
        }

        @GetMapping("/items")
        String list(@RequestParam(defaultValue = "20") @Max(100) int size) {
            return "ok";
        }

        @GetMapping("/items/{id}")
        String get(@PathVariable Long id) {
            throw ResourceNotFoundException.of("Item", id);
        }

        @PostMapping("/constraint")
        void constraint() {
            var violations = validator.validate(new FakeItemRequest(" ", "RH"));
            throw new ConstraintViolationException(violations);
        }

        @PostMapping("/conflict")
        void conflict() {
            throw new BusinessConflictException("Invalid transition CLOSED -> OPEN");
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("secret database password leaked");
        }
    }
}
