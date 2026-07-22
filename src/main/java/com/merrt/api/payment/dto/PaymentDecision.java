package com.merrt.api.payment.dto;

import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;

/**
 * Outcome bundle produced by the {@code PaymentRouter}.
 *
 * <p>Carries the resolved {@link Outcome}, the ISO-8583-style decline code
 * (when applicable), a human-readable reason and a status string for the
 * TMF676 response body.</p>
 */
@Value
@Builder
public class PaymentDecision {

    public enum Outcome { APPROVED, DECLINED, THREE_DS_CHALLENGE, FRAUD_REVIEW }

    Outcome outcome;
    String status;
    String reasonCode;
    String reasonMessage;
    String cardBrand;
    String maskedCardNumber;
    String lastFourDigits;
    String authorizationCode;
    String challengeUrl;
    BigDecimal capturedAmount;
}
