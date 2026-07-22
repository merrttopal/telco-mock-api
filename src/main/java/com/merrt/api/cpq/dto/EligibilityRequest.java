package com.merrt.api.cpq.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(name = "EligibilityRequest", description = "Input for /quote/eligibility. Demonstrates rule chain: age → status → document.")
public class EligibilityRequest {

    @NotNull
    @Schema(example = "cust-1001", description = "Customer id.")
    private String customerId;

    @Schema(example = "Demo Customer One")
    private String customerName;

    @Schema(example = "35", description = "Customers below 18 are flagged as AGE-RESTRICTION.")
    private Integer customerAge;

    @Schema(example = "ACTIVE", description = "PROSPECT, ACTIVE or CHURNED. CHURNED → CUSTOMER-CHURNED block.")
    private String customerStatus;

    @Schema(example = "true",
            description = "Identity document attached? false → DOCUMENT-MISSING block.")
    private Boolean documentAttached;

    @Schema(example = "TR")
    private String country;

    @NotNull
    @Schema(example = "[\"offer-infinity-fiber\",\"offer-pro-mobile\"]",
            description = "Offerings to evaluate. Each yields an eligibility verdict in the response.")
    private List<String> productOfferingIds;
}
