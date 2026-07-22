package com.merrt.api.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.dynamic.TelcoDataFactory;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import com.merrt.api.payment.dto.PaymentDecision;
import com.merrt.api.payment.dto.PaymentRequest;
import com.merrt.api.payment.dto.RecurringPaymentRequest;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/**
 * TMF676 Payment + RecurringPayment service.
 *
 * <p>Combines the conditional-logic {@link PaymentRouter} (which decides
 * approve / decline / 3DS / fraud-review based on request input) with the
 * dynamic JSON template engine to produce TMF-shaped response bodies.</p>
 */
@Service
public class PaymentService {

    private final DynamicResponseBuilder builder;
    private final PaymentRouter router;
    private final TelcoDataFactory factory;
    private final ObjectMapper objectMapper;

    public PaymentService(DynamicResponseBuilder builder,
                          PaymentRouter router,
                          TelcoDataFactory factory,
                          ObjectMapper objectMapper) {
        this.builder = builder;
        this.router = router;
        this.factory = factory;
        this.objectMapper = objectMapper;
    }

    private JsonNode generatePaymentList() {
        return objectMapper.valueToTree(factory.paymentList(factory.randomCount(5, 15)));
    }


    public PaymentResult process(PaymentRequest request) {
        PaymentDecision decision = router.decide(request);
        JsonNode body = builder.build("payment", "process", request, (node, bindings) -> {
            node.put("status", decision.getStatus());
            ObjectNode methodRef = objectMapper.createObjectNode();
            methodRef.put("name", decision.getCardBrand() + " **** " + decision.getLastFourDigits());
            methodRef.put("@type", "PaymentMethodRef");
            ObjectNode details = objectMapper.createObjectNode();
            details.put("@type", "TokenizedCard");
            details.put("brand", decision.getCardBrand());
            details.put("lastFourDigits", decision.getLastFourDigits());
            details.put("maskedCardNumber", decision.getMaskedCardNumber());
            methodRef.set("details", details);
            node.set("paymentMethod", methodRef);

            if (decision.getAuthorizationCode() != null) {
                node.put("authorizationCode", decision.getAuthorizationCode());
            }
            if (decision.getReasonCode() != null) {
                node.put("statusReasonCode", decision.getReasonCode());
                node.put("statusReason", decision.getReasonMessage());
            }
            if (decision.getChallengeUrl() != null) {
                ObjectNode challenge = objectMapper.createObjectNode();
                challenge.put("required", true);
                challenge.put("challengeUrl", decision.getChallengeUrl());
                challenge.put("@type", "ThreeDsChallenge");
                node.set("threeDs", challenge);
            }
        });
        return new PaymentResult(decision, body);
    }


    public JsonNode listPayments(String customerId, String status) {
        JsonNode all = generatePaymentList();
        return filterArray(all, node ->
                matches(node, "status", status)
                        && referenceMatches(node, "payer", "id", customerId));
    }

    public JsonNode getPayment(String id) {
        return findById(listPayments(null, null), "Payment", id);
    }


    public JsonNode listPaymentMethods(String customerId, String status) {
        JsonNode all = builder.build("payment/method", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "status", status)
                        && relatedPartyMatches(node, customerId));
    }

    public JsonNode getPaymentMethod(String id) {
        return findById(listPaymentMethods(null, null), "PaymentMethod", id);
    }


    public JsonNode scheduleRecurring(RecurringPaymentRequest request) {
        return builder.build("payment/recurring", "create", request, (node, bindings) -> {
            String startStr = request.getStartDate();
            OffsetDateTime start = startStr == null || startStr.isBlank()
                    ? OffsetDateTime.now()
                    : parseFlexibleDate(startStr);
            OffsetDateTime next = computeNext(start, request.getFrequency());
            node.put("nextDebitDate", DateTimeFormatter.ISO_LOCAL_DATE.format(next.toLocalDate()));
            node.put("appliedFrequency", request.getFrequency().toUpperCase(Locale.ROOT));
        });
    }

    public JsonNode listRecurring(String customerId, String status) {
        JsonNode all = builder.build("payment/recurring", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "status", status)
                        && referenceMatches(node, "payer", "id", customerId));
    }

    public JsonNode getRecurring(String id) {
        return findById(listRecurring(null, null), "RecurringPayment", id);
    }

    public JsonNode cancelRecurring(String id, String reason) {
        ObjectNode existing = (ObjectNode) findById(listRecurring(null, null), "RecurringPayment", id);
        existing.put("status", "CANCELLED");
        existing.put("cancelledDate", OffsetDateTime.now().toString());
        existing.put("cancellationReason", reason == null ? "Cancelled by customer request" : reason);
        return existing;
    }

    public JsonNode retryRecurring(String id) {
        ObjectNode existing = (ObjectNode) findById(listRecurring(null, null), "RecurringPayment", id);
        existing.put("status", "ACTIVE");
        existing.put("lastRetryDate", OffsetDateTime.now().toString());
        int retryCount = existing.path("retryCount").asInt(0) + 1;
        existing.put("retryCount", retryCount);
        existing.put("nextDebitDate", OffsetDateTime.now().plusDays(1).toLocalDate().toString());
        return existing;
    }


    private OffsetDateTime computeNext(OffsetDateTime start, String frequency) {
        return switch (frequency == null ? "MONTHLY" : frequency.toUpperCase(Locale.ROOT)) {
            case "DAILY" -> start.plusDays(1);
            case "WEEKLY" -> start.plusWeeks(1);
            case "QUARTERLY" -> start.plusMonths(3);
            case "ANNUALLY", "YEARLY" -> start.plusYears(1);
            case "HOURLY" -> start.plusHours(1);
            default -> start.plusMonths(1);
        };
    }

    private OffsetDateTime parseFlexibleDate(String value) {
        try {
            return OffsetDateTime.parse(value);
        } catch (Exception ignored) {
            try {
                return java.time.LocalDate.parse(value).atStartOfDay().atOffset(java.time.ZoneOffset.UTC);
            } catch (Exception alsoIgnored) {
                return OffsetDateTime.now();
            }
        }
    }

    private JsonNode filterArray(JsonNode array, java.util.function.Predicate<JsonNode> predicate) {
        if (!array.isArray()) return array;
        ArrayNode out = ((ArrayNode) array).arrayNode();
        for (JsonNode node : array) {
            if (predicate.test(node)) out.add(node);
        }
        return out;
    }

    private JsonNode findById(JsonNode array, String resourceType, String id) {
        if (array.isArray()) {
            for (JsonNode element : array) {
                if (element.hasNonNull("id") && id.equals(element.get("id").asText())) {
                    return element;
                }
            }
        }
        throw new MockResourceNotFoundException(resourceType, id);
    }

    private boolean matches(JsonNode node, String field, String expected) {
        if (expected == null || expected.isBlank()) return true;
        return node.hasNonNull(field)
                && node.get(field).asText().equalsIgnoreCase(expected);
    }

    private boolean referenceMatches(JsonNode node, String objectField, String idField, String expected) {
        if (expected == null || expected.isBlank()) return true;
        JsonNode ref = node.get(objectField);
        return ref != null && ref.hasNonNull(idField)
                && ref.get(idField).asText().equalsIgnoreCase(expected);
    }

    private boolean relatedPartyMatches(JsonNode node, String customerId) {
        if (customerId == null || customerId.isBlank()) return true;
        JsonNode parties = node.get("relatedParty");
        if (parties == null || !parties.isArray()) return false;
        String wanted = customerId.toLowerCase(Locale.ROOT);
        for (JsonNode rp : parties) {
            if (rp.hasNonNull("id") && rp.get("id").asText().toLowerCase(Locale.ROOT).equals(wanted)) {
                return true;
            }
        }
        return false;
    }

    public JsonNode refundPayment(String id, java.math.BigDecimal amount, String reason) {
        ObjectNode existing = (ObjectNode) findById(listPayments(null, null), "Payment", id);
        ObjectNode refund = (ObjectNode) existing.deepCopy();
        refund.put("id", "rfn-" + java.util.UUID.randomUUID().toString().substring(0, 8));
        refund.put("href", "/tmf-api/paymentManagement/v1/payment/" + refund.get("id").asText());
        refund.put("status", "refunded");
        refund.put("refundedFrom", id);
        refund.put("refundReason", reason == null ? "Refund processed by merrt.com.tr mock engine" : reason);
        refund.put("statusDate", OffsetDateTime.now().toString());
        if (amount != null) {
            ObjectNode amt = (ObjectNode) refund.get("amount");
            if (amt == null) {
                amt = objectMapper.createObjectNode();
                refund.set("amount", amt);
            }
            amt.put("value", amount.negate());
            amt.put("@type", "Money");
        }
        return refund;
    }

    public JsonNode retryPayment(String id) {
        ObjectNode existing = (ObjectNode) findById(listPayments(null, null), "Payment", id);
        ObjectNode retry = (ObjectNode) existing.deepCopy();
        retry.put("id", "ret-" + java.util.UUID.randomUUID().toString().substring(0, 8));
        retry.put("href", "/tmf-api/paymentManagement/v1/payment/" + retry.get("id").asText());
        retry.put("status", "succeeded");
        retry.put("retriedFrom", id);
        retry.put("retryAttempt", 1);
        retry.put("statusDate", OffsetDateTime.now().toString());
        retry.put("authorizationCode", "AUTH" + java.util.UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT));
        return retry;
    }

    public Map<String, Object> openSecureSession(PaymentRequest request) {
        PaymentDecision decision = router.decide(request);
        Map<String, Object> session = new java.util.LinkedHashMap<>();
        session.put("sessionId", java.util.UUID.randomUUID().toString());
        session.put("status", decision.getOutcome() == PaymentDecision.Outcome.THREE_DS_CHALLENGE ? "challenge_required" : "open");
        session.put("redirectUrl", decision.getChallengeUrl() == null
                ? "https://api.merrt.com.tr/payment/secure/" + java.util.UUID.randomUUID()
                : decision.getChallengeUrl());
        session.put("amount", Map.of("unit", request.getCurrency() == null ? "TRY" : request.getCurrency(),
                "value", request.getAmount(), "@type", "Money"));
        session.put("cardBrand", decision.getCardBrand());
        session.put("maskedCardNumber", decision.getMaskedCardNumber());
        session.put("threeDsRequired", decision.getOutcome() == PaymentDecision.Outcome.THREE_DS_CHALLENGE);
        session.put("expiresAt", OffsetDateTime.now().plusMinutes(15).toString());
        session.put("@type", "SecurePaymentSession");
        return session;
    }

    public Map<String, Object> handleSecureCallback(String sessionId, String status, String authCode) {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("sessionId", sessionId);
        boolean ok = "succeeded".equalsIgnoreCase(status) || "approved".equalsIgnoreCase(status) || status == null;
        result.put("status", ok ? "captured" : "declined");
        result.put("paymentId", "pay-" + java.util.UUID.randomUUID().toString().substring(0, 8));
        result.put("authorizationCode", ok
                ? (authCode == null ? "AUTH" + java.util.UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT) : authCode)
                : null);
        result.put("processedAt", OffsetDateTime.now().toString());
        result.put("@type", "SecurePaymentCallbackResult");
        return result;
    }

    public Map<String, Object> secureConfiguration(java.math.BigDecimal amount, String channel, String paymentMethod) {
        java.math.BigDecimal threshold = new java.math.BigDecimal("100.00");
        boolean secureRequired = amount != null && amount.compareTo(threshold) >= 0;
        boolean toleratedSystemFailure = !"channel-online".equalsIgnoreCase(channel);
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("amount", amount);
        out.put("channel", channel);
        out.put("paymentMethod", paymentMethod == null ? "credit-card" : paymentMethod);
        out.put("secureRequired", secureRequired);
        out.put("secureLimit", threshold);
        out.put("toleratedSystemFailure", toleratedSystemFailure);
        out.put("preAuthRequired", secureRequired);
        out.put("logPaymentFailure", true);
        out.put("@type", "SecurePaymentConfiguration");
        return out;
    }

    public record PaymentResult(PaymentDecision decision, JsonNode body) {}
}
