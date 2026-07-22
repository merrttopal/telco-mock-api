package com.merrt.api.payment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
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
@Schema(name = "PaymentRequest",
        description = "Input for /payment. The decision engine inspects cardNumber, CVV and amount to choose approved / declined / 3DS / fraud-review.")
public class PaymentRequest {

    @NotNull
    @Schema(example = "cust-1001",
            description = "Customer making the payment.")
    private String customerId;

    @Schema(example = "Demo Customer One")
    private String customerName;

    @Schema(example = "bill-acct-1001")
    private String billingAccountId;

    @NotNull
    @DecimalMin("0.01")
    @Schema(example = "899.90", description = "Decision thresholds: >10 000 → fraud review, >50 000 → declined LIMIT_EXCEEDED.")
    private BigDecimal amount;

    @Schema(example = "TRY", description = "ISO-4217 currency code. Defaults to TRY.")
    private String currency;

    @NotNull
    @Schema(example = "4111111111111111",
            description = "Test card. Specials: ends 0002 → INSUFFICIENT_FUNDS, ends 0036 → 3DS challenge, ends 0069 → INVALID_CARD, BIN starts 9 → GENERAL_DECLINE.")
    private String cardNumber;

    @Schema(example = "Demo Customer One")
    private String cardholderName;

    @Schema(example = "12/28")
    private String expiryDate;

    @Schema(example = "123", description = "CVV. 000 → CVV_INVALID decline.")
    private String cvv;

    @Schema(example = "Monthly subscription charge")
    private String description;

    @Schema(example = "channel-online")
    private String channel;

    @Schema(example = "false", description = "Force the 3-D Secure flow regardless of card.")
    private Boolean threeDsRequested;
}
