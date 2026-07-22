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
@Schema(name = "ProductOrderRequest",
        description = "Input for POST /productOrder. All meaningful fields are mirrored into the TMF622 response.")
public class ProductOrderRequest {

    @NotNull
    @Schema(example = "cust-1001",
            description = "Customer placing the order. Available demo customers: cust-1001, cust-1077, cust-2050.")
    private String customerId;

    @Schema(example = "Demo Customer One")
    private String customerName;

    @Schema(example = "quote-001",
            description = "Optional reference back to the originating quote.")
    private String quoteId;

    @Schema(example = "channel-online",
            description = "Sales channel id. See GET /tmf-api/referenceData/v1/channel.")
    private String channel;

    @Schema(example = "Fibre + mobile bundle for Demo Customer One")
    private String description;

    @Schema(example = "consumer", description = "Order category: consumer | enterprise | …")
    private String category;

    @Schema(example = "2", description = "TMF priority: 0 (highest) - 4 (lowest). Default 2.")
    private String priority;

    @Schema(example = "2026-06-01T00:00:00Z")
    private String requestedStartDate;

    @Schema(example = "2026-06-07T00:00:00Z")
    private String requestedCompletionDate;

    @Schema(example = "bill-acct-1001",
            description = "Billing account to charge. Available: bill-acct-1001, bill-acct-1077, bill-acct-2050.")
    private String billingAccountId;

    private List<RelatedParty> relatedParty;

    @Valid
    @NotEmpty
    @Schema(description = "One entry per offering being ordered.")
    private List<QuoteItemRequest> productOrderItem;
}
