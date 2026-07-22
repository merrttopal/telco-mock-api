package com.merrt.api.pcm.dto;

/**
 * Canonical TMF620 lifecycle status values for catalog entities.
 *
 * <p>This enum is intentionally lightweight — only the standard TMF set is
 * exposed. No vendor-specific or operator-specific extensions.</p>
 */
public enum LifecycleStatus {
    IN_STUDY,
    IN_DESIGN,
    IN_TEST,
    REJECTED,
    ACTIVE,
    LAUNCHED,
    RETIRED,
    OBSOLETE
}
