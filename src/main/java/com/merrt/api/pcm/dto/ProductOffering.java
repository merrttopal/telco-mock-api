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
 * TMF620 {@code ProductOffering} — what the operator actually sells.
 *
 * <p>Binds a {@link ProductSpecification} to commercial parameters
 * (pricing, channels, market segments, validity period). The same
 * underlying ProductSpecification can be packaged into multiple
 * ProductOfferings for different markets or channels.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProductOffering extends TmfEntity {

    private String name;
    private String description;
    private String version;
    private LifecycleStatus lifecycleStatus;
    private OffsetDateTime lastUpdate;
    private Boolean isBundle;
    private Boolean isSellable;
    private String statusReason;
    private TimePeriod validFor;
    private ProductSpecificationRef productSpecification;
    private List<CategoryRef> category;
    private List<ProductOfferingPriceRef> productOfferingPrice;
    private List<BundledProductOffering> bundledProductOffering;
    private List<ChannelRef> channel;
    private List<MarketSegmentRef> marketSegment;
}
