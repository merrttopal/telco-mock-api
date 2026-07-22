package com.merrt.api.common.exception;

/**
 * Raised when the requested mock resource (a domain object identified by id)
 * cannot be found in the static JSON corpus.
 *
 * <p>Maps to HTTP 404 via {@code GlobalExceptionHandler}.</p>
 */
public class MockResourceNotFoundException extends RuntimeException {

    private final String resourceType;
    private final String resourceId;

    public MockResourceNotFoundException(String resourceType, String resourceId) {
        super("%s with id '%s' not found".formatted(resourceType, resourceId));
        this.resourceType = resourceType;
        this.resourceId = resourceId;
    }

    public String getResourceType() {
        return resourceType;
    }

    public String getResourceId() {
        return resourceId;
    }
}
