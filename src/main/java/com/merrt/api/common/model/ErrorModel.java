package com.merrt.api.common.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Standard error payload aligned with the TM Forum TMF630 common error structure.
 *
 * <p>This is the universal error contract returned by every endpoint in the
 * mock engine. It intentionally exposes the {@code @type}/{@code @baseType}/
 * {@code @schemaLocation} polymorphism fields so downstream clients written
 * against real TMF APIs work without modification.</p>
 *
 * <p>Generic by design: no corporate identifiers, no proprietary fields.</p>
 *
 * @param code            short, application-specific error code (e.g. {@code "MERRT-PCM-001"})
 * @param reason          one-line human reason for the error
 * @param message         detailed message
 * @param status          HTTP status code as string (per TMF630)
 * @param referenceError  URL pointing to documentation about this error
 * @param timestamp       moment the error was emitted (ISO-8601)
 * @param path            request path that produced the error
 * @param requestId       correlation id for the request
 * @param errors          optional list of nested field-level errors
 * @param type            TMF polymorphism: concrete type discriminator
 * @param baseType        TMF polymorphism: base class discriminator
 * @param schemaLocation  TMF polymorphism: URL of the JSON schema
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorModel(
        String code,
        String reason,
        String message,
        String status,
        String referenceError,
        OffsetDateTime timestamp,
        String path,
        String requestId,
        List<FieldError> errors,
        @JsonProperty("@type") String type,
        @JsonProperty("@baseType") String baseType,
        @JsonProperty("@schemaLocation") String schemaLocation
) {

    /**
     * Field-level validation error detail.
     *
     * @param field     dotted path to the offending field (e.g. {@code "productOrderItem[0].quantity"})
     * @param rejected  rejected value, stringified
     * @param message   per-field reason
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FieldError(String field, String rejected, String message) {}

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String code;
        private String reason;
        private String message;
        private String status;
        private String referenceError;
        private OffsetDateTime timestamp = OffsetDateTime.now();
        private String path;
        private String requestId;
        private List<FieldError> errors;
        private String type = "Error";
        private String baseType;
        private String schemaLocation;

        public Builder code(String code) { this.code = code; return this; }
        public Builder reason(String reason) { this.reason = reason; return this; }
        public Builder message(String message) { this.message = message; return this; }
        public Builder status(String status) { this.status = status; return this; }
        public Builder referenceError(String referenceError) { this.referenceError = referenceError; return this; }
        public Builder timestamp(OffsetDateTime timestamp) { this.timestamp = timestamp; return this; }
        public Builder path(String path) { this.path = path; return this; }
        public Builder requestId(String requestId) { this.requestId = requestId; return this; }
        public Builder errors(List<FieldError> errors) { this.errors = errors; return this; }
        public Builder type(String type) { this.type = type; return this; }
        public Builder baseType(String baseType) { this.baseType = baseType; return this; }
        public Builder schemaLocation(String schemaLocation) { this.schemaLocation = schemaLocation; return this; }

        public ErrorModel build() {
            return new ErrorModel(code, reason, message, status, referenceError, timestamp,
                    path, requestId, errors, type, baseType, schemaLocation);
        }
    }
}
