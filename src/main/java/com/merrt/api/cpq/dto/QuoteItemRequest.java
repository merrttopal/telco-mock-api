package com.merrt.api.cpq.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "QuoteItemRequest", description = "A single line in a quote or product order request.")
public class QuoteItemRequest {

    @NotNull
    @Schema(example = "offer-infinity-fiber",
            description = "Product offering id. Available offerings: offer-infinity-fiber, offer-standard-mobile, "
                    + "offer-pro-mobile, offer-flex-prepaid, offer-traveler-roaming, offer-home-essentials, "
                    + "offer-enterprise-pool.")
    private String productOfferingId;

    @Schema(example = "Infinity Fiber Bundle", description = "Optional display name (engine looks the offering up if blank).")
    private String productOfferingName;

    @Schema(example = "spec-fiber-1g", description = "Optional product specification id.")
    private String productSpecificationId;

    @NotNull
    @Min(1)
    @Schema(example = "1", description = "Line quantity. Must be at least 1.")
    private Integer quantity;

    @Schema(example = "add",
            description = "TMF action. One of: add (default), modify, remove, noChange.")
    private String action;

    @Schema(example = "899.90",
            description = "Optional override of the catalog unit price. When set, this replaces the price looked up "
                    + "from the PCM catalogue for this line only.")
    private BigDecimal overrideUnitPrice;

    @Schema(example = "10",
            description = "Optional line-level percentage discount (0-100). Produces a priceAlteration entry on the response.")
    private BigDecimal discountPercentage;
}
