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
 * TMF620 {@code ProductSpecification} — the technical blueprint of a product
 * (mobile plan, broadband line, etc.) independent of commercial packaging.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProductSpecification extends TmfEntity {

    private String name;
    private String description;
    private String version;
    private String brand;
    private String productNumber;
    private Boolean isBundle;
    private LifecycleStatus lifecycleStatus;
    private OffsetDateTime lastUpdate;
    private TimePeriod validFor;
    private List<ProductSpecCharacteristic> productSpecCharacteristic;
    private List<RelatedParty> relatedParty;
}
