package com.merrt.api.common.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Generic response envelope.
 *
 * <p><b>Note:</b> TM Forum endpoints typically return domain objects directly
 * without an envelope (e.g. {@code GET /productOffering} returns a JSON array).
 * This envelope is reserved for non-TMF utility endpoints — health, mock
 * administration, scenario diagnostics — where a uniform wrapper improves
 * observability. TMF-aligned controllers should serialise domain objects raw.</p>
 *
 * @param requestId  correlation id (mirrors {@code X-Request-Id})
 * @param timestamp  server-side emission time
 * @param status     {@code "success"} or {@code "error"}
 * @param data       success payload (mutually exclusive with {@code error})
 * @param error      error payload (mutually exclusive with {@code data})
 * @param pagination optional page metadata for list payloads
 * @param <T>        response payload type
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResponseModel<T>(
        String requestId,
        OffsetDateTime timestamp,
        String status,
        T data,
        ErrorModel error,
        PaginationMeta pagination
) {

    public static <T> ResponseModel<T> success(T data) {
        return new ResponseModel<>(newRequestId(), OffsetDateTime.now(), "success", data, null, null);
    }

    public static <T> ResponseModel<T> success(T data, PaginationMeta pagination) {
        return new ResponseModel<>(newRequestId(), OffsetDateTime.now(), "success", data, null, pagination);
    }

    public static <T> ResponseModel<T> error(ErrorModel error) {
        return new ResponseModel<>(error.requestId() != null ? error.requestId() : newRequestId(),
                OffsetDateTime.now(), "error", null, error, null);
    }

    private static String newRequestId() {
        return UUID.randomUUID().toString();
    }
}
