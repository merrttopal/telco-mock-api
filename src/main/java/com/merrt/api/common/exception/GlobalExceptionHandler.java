package com.merrt.api.common.exception;

import com.merrt.api.common.model.ErrorModel;
import com.merrt.api.common.model.MockScenario;
import com.merrt.api.common.web.MockScenarioContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Centralised exception → {@link ErrorModel} translator.
 *
 * <p>Produces TMF630-shaped error bodies for every failure path:
 * scenario-triggered errors, validation errors, resource-not-found, and
 * the catch-all 500. Always reflects the current
 * {@link MockScenarioContext#requestId() requestId} for correlation.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MockScenarioException.class)
    public ResponseEntity<Object> handleScenario(MockScenarioException ex, HttpServletRequest request) {
        MockScenario scenario = ex.getScenario();
        if (ex.hasBody()) {
            return ResponseEntity.status(scenario.httpStatus()).body(ex.getBody());
        }
        ErrorModel body = ErrorModel.builder()
                .code("MERRT-" + scenario.name())
                .reason(scenario.headerValue())
                .message("Simulated scenario: " + scenario.headerValue())
                .status(String.valueOf(scenario.httpStatus().value()))
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();
        return ResponseEntity.status(scenario.httpStatus()).body(body);
    }

    @ExceptionHandler(MockResourceNotFoundException.class)
    public ResponseEntity<ErrorModel> handleNotFound(MockResourceNotFoundException ex, HttpServletRequest request) {
        ErrorModel body = ErrorModel.builder()
                .code("MERRT-NOT-FOUND")
                .reason("Resource not found")
                .message(ex.getMessage())
                .status("404")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorModel> handleBeanValidation(MethodArgumentNotValidException ex,
                                                           HttpServletRequest request) {
        List<ErrorModel.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toFieldError)
                .collect(Collectors.toList());
        return ResponseEntity.badRequest().body(buildValidationError(fieldErrors, request));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorModel> handleConstraintViolation(ConstraintViolationException ex,
                                                                HttpServletRequest request) {
        List<ErrorModel.FieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(v -> new ErrorModel.FieldError(
                        v.getPropertyPath() == null ? null : v.getPropertyPath().toString(),
                        v.getInvalidValue() == null ? null : v.getInvalidValue().toString(),
                        v.getMessage()))
                .collect(Collectors.toList());
        return ResponseEntity.badRequest().body(buildValidationError(fieldErrors, request));
    }

    @ExceptionHandler(org.springframework.security.authentication.BadCredentialsException.class)
    public ResponseEntity<ErrorModel> handleBadCredentials(
            org.springframework.security.authentication.BadCredentialsException ex,
            HttpServletRequest request) {
        ErrorModel body = ErrorModel.builder()
                .code("MERRT-UNAUTHORIZED")
                .reason("Invalid client credentials")
                .message(ex.getMessage() == null ? "Authentication failed" : ex.getMessage())
                .status("401")
                .referenceError("https://api.merrt.com.tr/docs/auth")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header("WWW-Authenticate", "Bearer realm=\"merrt.com.tr\", error=\"invalid_client\"")
                .body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorModel> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        ErrorModel body = ErrorModel.builder()
                .code("MERRT-BAD-REQUEST")
                .reason("Bad request")
                .message(ex.getMessage() == null ? "Invalid argument" : ex.getMessage())
                .status("400")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ErrorModel> handleNoHandler(NoHandlerFoundException ex, HttpServletRequest request) {
        ErrorModel body = ErrorModel.builder()
                .code("MERRT-ENDPOINT-NOT-FOUND")
                .reason("Endpoint not found")
                .message("No mock endpoint registered for " + ex.getHttpMethod() + " " + ex.getRequestURL())
                .status("404")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorModel> handleAny(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception in mock engine", ex);
        ErrorModel body = ErrorModel.builder()
                .code("MERRT-INTERNAL")
                .reason("Unexpected error")
                .message(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage())
                .status("500")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    private ErrorModel buildValidationError(List<ErrorModel.FieldError> fieldErrors, HttpServletRequest request) {
        return ErrorModel.builder()
                .code("MERRT-VALIDATION")
                .reason("Validation failed")
                .message("One or more fields are invalid")
                .status("400")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .errors(fieldErrors)
                .type("Error")
                .build();
    }

    private static ErrorModel.FieldError toFieldError(FieldError fe) {
        return new ErrorModel.FieldError(
                fe.getField(),
                fe.getRejectedValue() == null ? null : fe.getRejectedValue().toString(),
                fe.getDefaultMessage()
        );
    }
}
