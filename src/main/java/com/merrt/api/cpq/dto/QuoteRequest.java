package com.merrt.api.cpq.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.merrt.api.common.tmf.RelatedParty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "QuoteRequest",
        description = "Input for /quote/calculate and /quote/validate. Field values are mirrored back into the TMF648 response.")
public class QuoteRequest {

    @NotNull
    @Schema(example = "cust-1001", description = "Existing customer id. Try cust-1001, cust-1077 or cust-2050.")
    private String customerId;

    @Schema(example = "Demo Customer One", description = "Echoed into relatedParty[role=Customer].name")
    private String customerName;

    @Schema(example = "channel-online",
            description = "Sales channel. See GET /tmf-api/referenceData/v1/channel for the full list.")
    private String channel;

    @Schema(example = "segment-consumer",
            description = "Market segment. See GET /tmf-api/referenceData/v1/marketSegment.")
    private String marketSegment;

    @Schema(example = "TRY", description = "ISO-4217 currency code. Defaults to TRY when omitted.")
    private String currency;

    @Schema(example = "Quote prepared via merrt.com.tr sandbox")
    private String description;

    @Schema(example = "35", description = "Customer age — used by /quote/eligibility for age-restriction checks.")
    private Integer customerAge;

    private List<RelatedParty> relatedParty;

    @Valid
    @NotEmpty
    @Schema(description = "One entry per offering being quoted. Browse offerings with GET /tmf-api/productCatalogManagement/v4/productOffering.")
    private List<QuoteItemRequest> quoteItem;
}
