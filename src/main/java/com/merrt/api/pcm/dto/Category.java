package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.merrt.api.common.tmf.TimePeriod;
import com.merrt.api.common.tmf.TmfEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * TMF620 {@code Category} — a hierarchical grouping of product offerings
 * within a {@link Catalog}.
 *
 * <p>Categories may nest (subCategory[]) to model a tree, e.g.
 * <i>Mobile &gt; Postpaid &gt; Unlimited Plans</i>.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Category extends TmfEntity {

    private String name;
    private String description;
    private String version;
    private LifecycleStatus lifecycleStatus;
    private OffsetDateTime lastUpdate;
    private Boolean isRoot;
    private String parentId;
    private TimePeriod validFor;
    private List<ProductOfferingRef> productOffering;
    private List<CategoryRef> subCategory;
}
