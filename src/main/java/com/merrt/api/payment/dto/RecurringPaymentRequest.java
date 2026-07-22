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
@Schema(name = "RecurringPaymentRequest",
        description = "Schedule a recurring debit. nextDebitDate is computed from startDate + frequency.")
public class RecurringPaymentRequest {

    @NotNull
    @Schema(example = "cust-1001")
    private String customerId;

    @NotNull
    @Schema(example = "pm-cust-1001-visa",
            description = "Existing payment method id. Try: pm-cust-1001-visa, pm-cust-1077-mc, pm-cust-2050-bank-transfer.")
    private String paymentMethodId;

    @NotNull
    @Schema(example = "bill-acct-1001")
    private String billingAccountId;

    @NotNull
    @DecimalMin("0.01")
    @Schema(example = "899.90")
    private BigDecimal amount;

    @Schema(example = "TRY")
    private String currency;

    @NotNull
    @Schema(example = "MONTHLY",
            description = "Frequency. Supported: DAILY, WEEKLY, MONTHLY, QUARTERLY, ANNUALLY, HOURLY (testing only).")
    private String frequency;

    @Schema(example = "2026-06-01", description = "ISO-8601 date or datetime. Defaults to today.")
    private String startDate;

    @Schema(example = "2027-06-01", description = "Optional end date for fixed-term schedules.")
    private String endDate;

    @Schema(example = "12", description = "Optional max number of debits.")
    private Integer maxOccurrences;

    @Schema(example = "Monthly fibre subscription")
    private String description;
}
