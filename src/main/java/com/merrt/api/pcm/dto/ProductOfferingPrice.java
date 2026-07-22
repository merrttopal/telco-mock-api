package com.merrt.api.pcm.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.merrt.api.common.tmf.Money;
import com.merrt.api.common.tmf.Quantity;
import com.merrt.api.common.tmf.TimePeriod;
import com.merrt.api.common.tmf.TmfEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * TMF620 {@code ProductOfferingPrice} — the monetary terms attached to a
 * {@link ProductOffering}.
 *
 * <p>Supports one-time, recurring and usage-based pricing through the
 * {@code priceType} discriminator.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProductOfferingPrice extends TmfEntity {

    private String name;
    private String description;
    private String version;

    /** One of {@code recurring}, {@code oneTime}, {@code usage}, {@code custom}. */
    private String priceType;

    /** One of {@code day}, {@code week}, {@code month}, {@code year}. */
    private String recurringChargePeriodType;

    private Integer recurringChargePeriodLength;
    private String unitOfMeasure;
    private LifecycleStatus lifecycleStatus;
    private OffsetDateTime lastUpdate;
    private TimePeriod validFor;
    private Money price;
    private BigDecimal percentage;
    private Boolean isBundle;
    private Quantity quantity;
}
