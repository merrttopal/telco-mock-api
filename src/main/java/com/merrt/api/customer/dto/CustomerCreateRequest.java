package com.merrt.api.customer.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.merrt.api.common.tmf.Characteristic;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "CustomerCreateRequest", description = "TMF629 Customer creation payload. Mirrors back into the response and seeds contactMedium[] from email + phone.")
public class CustomerCreateRequest {

    @NotNull
    @Schema(example = "John Doe", description = "Full customer name. Required.")
    private String name;

    @Schema(example = "Individual", description = "Individual or Organization.")
    private String partyType;

    @Schema(example = "John")
    private String firstName;

    @Schema(example = "Doe")
    private String lastName;

    @Schema(example = "Acme Trading Co.", description = "Trading name (organizations only).")
    private String tradingName;

    @Schema(example = "john.doe@example.com",
            description = "Goes into contactMedium[] as an Email entry with preferred=true.")
    private String email;

    @Schema(example = "+90 555 123 4567",
            description = "Goes into contactMedium[] as a Phone entry with preferred=false.")
    private String phoneNumber;

    @Schema(example = "ACTIVE", description = "PROSPECT, ACTIVE, SUSPENDED or CHURNED. Default ACTIVE.")
    private String status;

    @Schema(example = "CONSUMER", description = "CONSUMER, SMB or ENTERPRISE.")
    private String segment;

    @Schema(example = "TR", description = "ISO-3166 alpha-2 country code.")
    private String country;

    @Schema(example = "en", description = "Preferred language (ISO 639-1).")
    private String preferredLanguage;

    private List<Characteristic> characteristic;
    private Map<String, Object> additionalAttributes;
}
