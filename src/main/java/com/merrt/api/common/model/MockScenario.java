package com.merrt.api.common.model;

import org.springframework.http.HttpStatus;

import java.util.Locale;

/**
 * Enumerates the behavior modes the mock engine can simulate.
 *
 * <p>Selected per-request via the {@code X-Mock-Scenario} HTTP header.
 * The {@link #headerValue()} is what the client sends; the {@link #fileSuffix()}
 * is what the {@code JsonMockProvider} looks for in the file system layout
 * (e.g. {@code mocks/pcm/catalog/list.not-found.json}).</p>
 */
public enum MockScenario {

    SUCCESS("success", HttpStatus.OK, false),
    NOT_FOUND("not-found", HttpStatus.NOT_FOUND, true),
    VALIDATION_ERROR("validation-error", HttpStatus.BAD_REQUEST, true),
    UNAUTHORIZED("unauthorized", HttpStatus.UNAUTHORIZED, true),
    FORBIDDEN("forbidden", HttpStatus.FORBIDDEN, true),
    CONFLICT("conflict", HttpStatus.CONFLICT, true),
    PAYMENT_DECLINED("payment-declined", HttpStatus.PAYMENT_REQUIRED, true),
    INSUFFICIENT_FUNDS("insufficient-funds", HttpStatus.UNPROCESSABLE_ENTITY, true),
    TIMEOUT("timeout", HttpStatus.GATEWAY_TIMEOUT, true),
    SERVER_ERROR("server-error", HttpStatus.INTERNAL_SERVER_ERROR, true),
    SERVICE_UNAVAILABLE("service-unavailable", HttpStatus.SERVICE_UNAVAILABLE, true);

    private final String headerValue;
    private final HttpStatus httpStatus;
    private final boolean failure;

    MockScenario(String headerValue, HttpStatus httpStatus, boolean failure) {
        this.headerValue = headerValue;
        this.httpStatus = httpStatus;
        this.failure = failure;
    }

    public String headerValue() {
        return headerValue;
    }

    /**
     * Filename suffix matching {@link #headerValue()} (kebab-case).
     * For {@code SUCCESS} this is also "success", though success files
     * typically use the bare operation name without suffix.
     */
    public String fileSuffix() {
        return headerValue;
    }

    public HttpStatus httpStatus() {
        return httpStatus;
    }

    public boolean isFailure() {
        return failure;
    }

    /**
     * Resolves a scenario from the raw header value, case-insensitively.
     * Accepts both kebab-case ("not-found") and snake_case ("NOT_FOUND") inputs.
     *
     * @param raw header value or {@code null}
     * @return matching scenario, or {@link #SUCCESS} when input is blank/unknown
     */
    public static MockScenario fromHeader(String raw) {
        if (raw == null || raw.isBlank()) {
            return SUCCESS;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        for (MockScenario scenario : values()) {
            if (scenario.headerValue.equals(normalized)) {
                return scenario;
            }
        }
        // Fall back to enum name match (e.g. "TIMEOUT")
        try {
            return MockScenario.valueOf(raw.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            return SUCCESS;
        }
    }
}
