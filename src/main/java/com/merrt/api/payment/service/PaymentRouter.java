package com.merrt.api.payment.service;

import com.merrt.api.payment.dto.PaymentDecision;
import com.merrt.api.payment.dto.PaymentRequest;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Decision engine that maps a {@link PaymentRequest} to a deterministic
 * {@link PaymentDecision} — the brain behind the conditional-logic mock.
 *
 * <h3>Rules (evaluated top-down, first match wins)</h3>
 * <ol>
 *   <li>Card number ending in {@code 0002} → DECLINED, code {@code 51}
 *       ({@code INSUFFICIENT_FUNDS}).</li>
 *   <li>Card number ending in {@code 0036} or {@code threeDsRequested=true}
 *       → THREE_DS_CHALLENGE.</li>
 *   <li>Card number ending in {@code 0069} → DECLINED, code {@code 14}
 *       ({@code INVALID_CARD}).</li>
 *   <li>Card BIN starts with {@code 9} → DECLINED, code {@code 99}
 *       ({@code GENERAL_DECLINE}).</li>
 *   <li>CVV equals {@code "000"} → DECLINED, code {@code 82}
 *       ({@code CVV_INVALID}).</li>
 *   <li>{@code amount > 50 000} → DECLINED, code {@code 61}
 *       ({@code LIMIT_EXCEEDED}).</li>
 *   <li>{@code amount > 10 000} → FRAUD_REVIEW (HTTP 202 / status
 *       {@code pending}).</li>
 *   <li>Otherwise → APPROVED with a synthesised authorization code.</li>
 * </ol>
 *
 * <p>Card BIN routing for brand detection: {@code 4} → Visa, {@code 5} →
 * Mastercard, {@code 34/37} → Amex, {@code 6} → Discover, else
 * {@code Unknown}.</p>
 */
@Component
public class PaymentRouter {

    public PaymentDecision decide(PaymentRequest request) {
        String pan = sanitize(request.getCardNumber());
        String last4 = pan.length() >= 4 ? pan.substring(pan.length() - 4) : pan;
        String masked = mask(pan);
        String brand = detectBrand(pan);
        BigDecimal amount = request.getAmount();

        // Specific test cards by last 4 digits
        if (pan.endsWith("0002")) {
            return decline("51", "INSUFFICIENT_FUNDS",
                    "The card has insufficient funds to cover the requested amount.",
                    brand, masked, last4);
        }
        if (pan.endsWith("0036") || Boolean.TRUE.equals(request.getThreeDsRequested())) {
            return PaymentDecision.builder()
                    .outcome(PaymentDecision.Outcome.THREE_DS_CHALLENGE)
                    .status("pending")
                    .reasonCode("3DS_REQUIRED")
                    .reasonMessage("3-D Secure challenge is required to complete this payment.")
                    .cardBrand(brand)
                    .maskedCardNumber(masked)
                    .lastFourDigits(last4)
                    .challengeUrl("https://api.merrt.com.tr/payment/3ds/" + UUID.randomUUID())
                    .capturedAmount(BigDecimal.ZERO)
                    .build();
        }
        if (pan.endsWith("0069")) {
            return decline("14", "INVALID_CARD",
                    "Invalid card number — the issuer rejected the request.",
                    brand, masked, last4);
        }
        if (pan.startsWith("9")) {
            return decline("99", "GENERAL_DECLINE",
                    "General decline — please contact the card issuer.",
                    brand, masked, last4);
        }
        if (request.getCvv() != null && "000".equals(request.getCvv())) {
            return decline("82", "CVV_INVALID",
                    "Cryptographic verification of the CVV failed.",
                    brand, masked, last4);
        }
        if (amount != null && amount.compareTo(new BigDecimal("50000")) > 0) {
            return decline("61", "LIMIT_EXCEEDED",
                    "Transaction amount exceeds the per-transaction limit on the card.",
                    brand, masked, last4);
        }
        if (amount != null && amount.compareTo(new BigDecimal("10000")) > 0) {
            return PaymentDecision.builder()
                    .outcome(PaymentDecision.Outcome.FRAUD_REVIEW)
                    .status("pending")
                    .reasonCode("FRAUD_REVIEW")
                    .reasonMessage("Payment is held for manual fraud review (amount exceeds 10 000 threshold).")
                    .cardBrand(brand)
                    .maskedCardNumber(masked)
                    .lastFourDigits(last4)
                    .capturedAmount(BigDecimal.ZERO)
                    .build();
        }

        // Approve
        return PaymentDecision.builder()
                .outcome(PaymentDecision.Outcome.APPROVED)
                .status("succeeded")
                .reasonCode("00")
                .reasonMessage("Approved")
                .cardBrand(brand)
                .maskedCardNumber(masked)
                .lastFourDigits(last4)
                .authorizationCode(authCode())
                .capturedAmount(amount == null ? BigDecimal.ZERO : amount)
                .build();
    }


    private PaymentDecision decline(String code, String reason, String message,
                                    String brand, String masked, String last4) {
        return PaymentDecision.builder()
                .outcome(PaymentDecision.Outcome.DECLINED)
                .status("failed")
                .reasonCode(code)
                .reasonMessage(message)
                .cardBrand(brand)
                .maskedCardNumber(masked)
                .lastFourDigits(last4)
                .capturedAmount(BigDecimal.ZERO)
                .build();
    }

    private static String sanitize(String pan) {
        return pan == null ? "" : pan.replaceAll("[^0-9]", "");
    }

    private static String mask(String pan) {
        if (pan.length() <= 4) return pan;
        String last4 = pan.substring(pan.length() - 4);
        return "*".repeat(pan.length() - 4) + last4;
    }

    private static String detectBrand(String pan) {
        if (pan.isEmpty()) return "Unknown";
        char first = pan.charAt(0);
        if (first == '4') return "Visa";
        if (first == '5') return "Mastercard";
        if (pan.startsWith("34") || pan.startsWith("37")) return "Amex";
        if (first == '6') return "Discover";
        if (pan.startsWith("9")) return "Test";
        return "Unknown";
    }

    private static String authCode() {
        return String.format("AUTH%06d", (int) (Math.random() * 1_000_000));
    }
}
