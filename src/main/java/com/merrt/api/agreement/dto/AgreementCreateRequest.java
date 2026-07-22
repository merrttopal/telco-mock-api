package com.merrt.api.agreement.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(name = "AgreementCreateRequest",
        description = "TMF651 Agreement creation. agreementPeriod.endDateTime is computed from now + termMonths.")
public class AgreementCreateRequest {

    @NotNull
    @Schema(example = "cust-1001")
    private String customerId;

    @Schema(example = "Demo Customer One")
    private String customerName;

    @Schema(example = "Fibre 24-month consumer agreement")
    private String name;

    @Schema(example = "Bundle agreement covering fibre + voice for 24 months")
    private String description;

    @Schema(example = "ProductAgreement",
            description = "ProductAgreement, ServiceAgreement or ProductOfferingAgreement.")
    private String agreementType;

    @Schema(example = "24", description = "Term length in months. Defaults to 12.")
    private Integer termMonths;

    @Schema(example = "true")
    private Boolean autoRenew;

    @Schema(example = "Customer accepted the standard subscriber terms.")
    private String statementOfIntent;

    @NotEmpty
    @Schema(example = "[\"offer-infinity-fiber\"]",
            description = "Offerings included in the agreement.")
    private List<String> productOfferingIds;
}
