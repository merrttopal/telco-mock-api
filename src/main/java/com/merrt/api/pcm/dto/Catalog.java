package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.merrt.api.common.tmf.RelatedParty;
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
 * TMF620 {@code Catalog} — a container that groups product offerings into a
 * coherent commercial portfolio.
 *
 * <p>Typical example: a "Mobile Catalog" grouping all mobile product
 * offerings versus a "Fixed Line Catalog" grouping landline + fibre offers.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Catalog extends TmfEntity {

    private String name;
    private String description;
    private String version;
    private String catalogType;
    private LifecycleStatus lifecycleStatus;
    private OffsetDateTime lastUpdate;
    private TimePeriod validFor;
    private List<CategoryRef> category;
    private List<RelatedParty> relatedParty;
}
