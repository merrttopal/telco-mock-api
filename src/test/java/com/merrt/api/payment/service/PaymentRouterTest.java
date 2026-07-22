package com.merrt.api.payment.service;

import com.merrt.api.payment.dto.PaymentDecision;
import com.merrt.api.payment.dto.PaymentRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression tests for {@link PaymentRouter} — the conditional-logic V2 brain.
 *
 * <p>Each case maps a synthetic payment request to the expected
 * {@link PaymentDecision.Outcome} and decline code per the documented
 * routing matrix.</p>
 */
class PaymentRouterTest {

    private final PaymentRouter router = new PaymentRouter();

    private PaymentRequest req(String pan, BigDecimal amount, String cvv) {
        return PaymentRequest.builder()
                .customerId("cust-1")
                .amount(amount == null ? new BigDecimal("100.00") : amount)
                .currency("TRY")
                .cardNumber(pan)
                .cvv(cvv == null ? "123" : cvv)
                .cardholderName("Test")
                .build();
    }

    @Test
    @DisplayName("Visa with safe amount → APPROVED, auth code populated")
    void approvedVisa() {
        PaymentDecision decision = router.decide(req("4111111111111111", new BigDecimal("250.00"), "123"));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.APPROVED);
        assertThat(decision.getStatus()).isEqualTo("succeeded");
        assertThat(decision.getReasonCode()).isEqualTo("00");
        assertThat(decision.getCardBrand()).isEqualTo("Visa");
        assertThat(decision.getLastFourDigits()).isEqualTo("1111");
        assertThat(decision.getMaskedCardNumber()).isEqualTo("************1111");
        assertThat(decision.getAuthorizationCode()).startsWith("AUTH");
        assertThat(decision.getCapturedAmount()).isEqualByComparingTo("250.00");
    }

    @Test
    @DisplayName("Mastercard BIN → brand=Mastercard")
    void mastercardBrand() {
        PaymentDecision decision = router.decide(req("5555444433332222", null, null));
        assertThat(decision.getCardBrand()).isEqualTo("Mastercard");
        assertThat(decision.getLastFourDigits()).isEqualTo("2222");
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.APPROVED);
    }

    @Test
    @DisplayName("Amex BIN (34/37) → brand=Amex")
    void amexBrand() {
        PaymentDecision decision = router.decide(req("378282246310005", null, null));
        assertThat(decision.getCardBrand()).isEqualTo("Amex");
    }

    @Test
    @DisplayName("Discover BIN (6) → brand=Discover")
    void discoverBrand() {
        PaymentDecision decision = router.decide(req("6011000990139424", null, null));
        assertThat(decision.getCardBrand()).isEqualTo("Discover");
    }

    @Test
    @DisplayName("Card ending 0002 → DECLINED 51 INSUFFICIENT_FUNDS")
    void declineInsufficientFunds() {
        PaymentDecision decision = router.decide(req("4000000000000002", null, null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.DECLINED);
        assertThat(decision.getReasonCode()).isEqualTo("51");
        assertThat(decision.getReasonMessage()).contains("insufficient funds");
        assertThat(decision.getCapturedAmount()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Card ending 0036 → THREE_DS_CHALLENGE with challenge URL")
    void threeDsChallenge() {
        PaymentDecision decision = router.decide(req("4000000000000036", null, null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.THREE_DS_CHALLENGE);
        assertThat(decision.getStatus()).isEqualTo("pending");
        assertThat(decision.getChallengeUrl()).startsWith("https://api.merrt.com.tr/payment/3ds/");
        assertThat(decision.getReasonCode()).isEqualTo("3DS_REQUIRED");
    }

    @Test
    @DisplayName("threeDsRequested=true → THREE_DS_CHALLENGE regardless of card")
    void forced3dsViaFlag() {
        PaymentRequest request = PaymentRequest.builder()
                .customerId("cust-1")
                .amount(new BigDecimal("50"))
                .cardNumber("4111111111111111")
                .cvv("123")
                .threeDsRequested(true)
                .build();
        PaymentDecision decision = router.decide(request);
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.THREE_DS_CHALLENGE);
    }

    @Test
    @DisplayName("Card ending 0069 → DECLINED 14 INVALID_CARD")
    void invalidCard() {
        PaymentDecision decision = router.decide(req("4000000000000069", null, null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.DECLINED);
        assertThat(decision.getReasonCode()).isEqualTo("14");
        assertThat(decision.getReasonMessage()).contains("Invalid");
    }

    @Test
    @DisplayName("BIN starting with 9 → DECLINED 99 GENERAL_DECLINE")
    void generalDecline() {
        PaymentDecision decision = router.decide(req("9999999999999999", null, null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.DECLINED);
        assertThat(decision.getReasonCode()).isEqualTo("99");
        assertThat(decision.getCardBrand()).isEqualTo("Test");
    }

    @Test
    @DisplayName("CVV 000 → DECLINED 82 CVV_INVALID")
    void cvvInvalid() {
        PaymentDecision decision = router.decide(req("4111111111111111", null, "000"));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.DECLINED);
        assertThat(decision.getReasonCode()).isEqualTo("82");
    }

    @Test
    @DisplayName("Amount > 50000 → DECLINED 61 LIMIT_EXCEEDED")
    void limitExceeded() {
        PaymentDecision decision = router.decide(req("4111111111111111", new BigDecimal("75000"), null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.DECLINED);
        assertThat(decision.getReasonCode()).isEqualTo("61");
    }

    @Test
    @DisplayName("Amount > 10000 and <= 50000 → FRAUD_REVIEW")
    void fraudReviewBand() {
        PaymentDecision decision = router.decide(req("4111111111111111", new BigDecimal("15000"), null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.FRAUD_REVIEW);
        assertThat(decision.getStatus()).isEqualTo("pending");
        assertThat(decision.getReasonCode()).isEqualTo("FRAUD_REVIEW");
    }

    @Test
    @DisplayName("Amount exactly 50000 stays in FRAUD_REVIEW band (boundary)")
    void boundary50000() {
        PaymentDecision decision = router.decide(req("4111111111111111", new BigDecimal("50000"), null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.FRAUD_REVIEW);
    }

    @Test
    @DisplayName("Amount exactly 10000 is APPROVED (boundary - 10000 is not > 10000)")
    void boundary10000() {
        PaymentDecision decision = router.decide(req("4111111111111111", new BigDecimal("10000"), null));
        assertThat(decision.getOutcome()).isEqualTo(PaymentDecision.Outcome.APPROVED);
    }

    @Test
    @DisplayName("Card numbers with spaces/dashes are sanitised before parsing")
    void sanitisesCardNumber() {
        PaymentDecision decision = router.decide(req("4000-0000 0000 0002", new BigDecimal("100"), null));
        assertThat(decision.getReasonCode()).isEqualTo("51");
        assertThat(decision.getLastFourDigits()).isEqualTo("0002");
    }

    @Test
    @DisplayName("Raw PAN is NEVER returned — only masked card number")
    void neverExposeRawPan() {
        PaymentDecision decision = router.decide(req("4111111111111111", null, null));
        assertThat(decision.getMaskedCardNumber()).doesNotContain("4111111111111111");
        assertThat(decision.getMaskedCardNumber()).endsWith("1111");
        assertThat(decision.getMaskedCardNumber()).startsWith("****");
    }
}
