package dev.policypilot.common.api;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import dev.policypilot.security.DepartmentAccessDeniedException;

/**
 * Tratamento global de erros padronizado em <b>RFC 7807</b> ({@link ProblemDetail}).
 *
 * <p>Todas as respostas de erro contêm {@code type}, {@code title}, {@code status},
 * {@code detail}, {@code instance} e {@code timestamp}; erros de validação incluem
 * também o mapa {@code errors} (campo → mensagem), conforme {@code docs/API_CONTRACT.md}.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    static final String TIMESTAMP = "timestamp";
    static final String ERRORS = "errors";
    static final String VALIDATION_TITLE = "Validation Failed";
    static final String VALIDATION_DETAIL = "One or more fields are invalid";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    // ---------------------------------------------------------------------
    // Exceções de domínio da aplicação
    // ---------------------------------------------------------------------

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return problem(request.getRequestURI(), HttpStatus.NOT_FOUND, ProblemTypes.RESOURCE_NOT_FOUND,
                "Resource Not Found", ex.getMessage());
    }

    @ExceptionHandler(BusinessConflictException.class)
    public ProblemDetail handleBusinessConflict(BusinessConflictException ex, HttpServletRequest request) {
        return problem(request.getRequestURI(), HttpStatus.CONFLICT, ProblemTypes.CONFLICT,
                "Conflict", ex.getMessage());
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ProblemDetail handleInvalidRequest(InvalidRequestException ex, HttpServletRequest request) {
        return validationProblem(request.getRequestURI(), Map.of(ex.getField(), ex.getReason()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        boolean invalidToken = ex instanceof InvalidBearerTokenException;
        String detail = invalidToken
                ? "Invalid or expired Bearer token"
                : "Full authentication is required to access this resource";
        String wwwAuthenticate = invalidToken
                ? "Bearer error=\"invalid_token\""
                : "Bearer";
        ProblemDetail body = problem(request.getRequestURI(), HttpStatus.UNAUTHORIZED, ProblemTypes.UNAUTHORIZED,
                "Unauthorized", detail);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, wwwAuthenticate)
                .body(body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        String detail = ex instanceof DepartmentAccessDeniedException
                ? ex.getMessage()
                : "You do not have permission to access this resource";
        return problem(request.getRequestURI(), HttpStatus.FORBIDDEN, ProblemTypes.FORBIDDEN,
                "Forbidden", detail);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            errors.putIfAbsent(lastPathNode(violation.getPropertyPath().toString()), violation.getMessage());
        }
        return validationProblem(request.getRequestURI(), errors);
    }

    /**
     * Fallback de segurança: nunca vaza stack trace ou mensagem interna ao cliente.
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error while processing {} {}", request.getMethod(), request.getRequestURI(), ex);
        return problem(request.getRequestURI(), HttpStatus.INTERNAL_SERVER_ERROR, ProblemTypes.INTERNAL_ERROR,
                "Internal Server Error",
                "An unexpected error occurred. Please contact support if the problem persists.");
    }

    // ---------------------------------------------------------------------
    // Exceções padrão do Spring MVC (sobrescritas para enriquecer o contrato)
    // ---------------------------------------------------------------------

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), messageOf(fieldError));
        }
        for (ObjectError globalError : ex.getBindingResult().getGlobalErrors()) {
            errors.putIfAbsent(globalError.getObjectName(), messageOf(globalError));
        }
        return ResponseEntity.badRequest().headers(headers).body(validationProblem(pathOf(request), errors));
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getParameterValidationResults().forEach(result -> {
            String name = result.getMethodParameter().getParameterName();
            String key = name != null ? name : "arg" + result.getMethodParameter().getParameterIndex();
            result.getResolvableErrors().stream()
                    .findFirst()
                    .ifPresent(error -> errors.putIfAbsent(key, messageOf(error)));
        });
        return ResponseEntity.badRequest().headers(headers).body(validationProblem(pathOf(request), errors));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = problem(pathOf(request), HttpStatus.BAD_REQUEST, ProblemTypes.MALFORMED_REQUEST,
                "Malformed Request", "Request body is missing or could not be parsed");
        return ResponseEntity.badRequest().headers(headers).body(body);
    }

    /**
     * Ponto único por onde passam as respostas das demais exceções padrão do Spring MVC
     * (404 de rota inexistente, 405, 415, etc.): garante {@code type}, {@code instance}
     * e {@code timestamp} no {@link ProblemDetail} gerado pelo framework.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail problemDetail) {
            enrich(problemDetail, pathOf(request));
        }
        return response;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private ProblemDetail validationProblem(String path, Map<String, String> errors) {
        ProblemDetail problemDetail = problem(path, HttpStatus.BAD_REQUEST, ProblemTypes.VALIDATION_ERROR,
                VALIDATION_TITLE, buildValidationDetail(errors));
        problemDetail.setProperty(ERRORS, errors);
        return problemDetail;
    }

    private ProblemDetail problem(String path, HttpStatus status, URI type, String title, String detail) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setType(type);
        problemDetail.setTitle(title);
        problemDetail.setInstance(toUri(path));
        problemDetail.setProperty(TIMESTAMP, Instant.now(clock));
        return problemDetail;
    }

    private void enrich(ProblemDetail problemDetail, String path) {
        if (problemDetail.getType() == null || "about:blank".equals(problemDetail.getType().toString())) {
            HttpStatus resolved = HttpStatus.resolve(problemDetail.getStatus());
            String slug = resolved != null
                    ? resolved.name().toLowerCase(Locale.ROOT).replace('_', '-')
                    : "http-" + problemDetail.getStatus();
            problemDetail.setType(ProblemTypes.of(slug));
        }
        if (problemDetail.getInstance() == null) {
            problemDetail.setInstance(toUri(path));
        }
        if (problemDetail.getProperties() == null || !problemDetail.getProperties().containsKey(TIMESTAMP)) {
            problemDetail.setProperty(TIMESTAMP, Instant.now(clock));
        }
    }

    private static String pathOf(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            return servletWebRequest.getRequest().getRequestURI();
        }
        return null;
    }

    private static URI toUri(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        try {
            return URI.create(path);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String buildValidationDetail(Map<String, String> errors) {
        if (errors.size() == 1) {
            Map.Entry<String, String> only = errors.entrySet().iterator().next();
            return "Field '%s' %s".formatted(only.getKey(), only.getValue());
        }
        return VALIDATION_DETAIL;
    }

    private static String messageOf(MessageSourceResolvable error) {
        return error.getDefaultMessage() != null ? error.getDefaultMessage() : "is invalid";
    }

    private static String lastPathNode(String propertyPath) {
        int lastDot = propertyPath.lastIndexOf('.');
        return lastDot >= 0 ? propertyPath.substring(lastDot + 1) : propertyPath;
    }
}
