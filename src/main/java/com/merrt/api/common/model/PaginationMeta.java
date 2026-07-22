package com.merrt.api.common.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Pagination metadata for list endpoints.
 *
 * <p>Mirrors TM Forum {@code X-Total-Count} / {@code Range} conventions but
 * is offered as a body-level object for utility endpoints that do not use
 * the standard TMF header-based pagination.</p>
 *
 * @param offset      zero-based offset of the first item in the current page
 * @param limit       page size requested
 * @param totalCount  total number of items in the underlying collection
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaginationMeta(int offset, int limit, long totalCount) {

    public static PaginationMeta of(int offset, int limit, long totalCount) {
        return new PaginationMeta(offset, limit, totalCount);
    }
}
