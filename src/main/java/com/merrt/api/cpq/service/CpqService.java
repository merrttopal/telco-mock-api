package com.merrt.api.cpq.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.dynamic.TelcoDataFactory;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import com.merrt.api.cpq.dto.EligibilityRequest;
import com.merrt.api.cpq.dto.OrderStateUpdateRequest;
import com.merrt.api.cpq.dto.ProductOrderRequest;
import com.merrt.api.cpq.dto.QuoteRequest;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Service layer for the CPQ domain — TMF648 Quote and TMF622 ProductOrder.
 *
 * <p>This is the heart of the V2 dynamic engine: requests are echoed into
 * templates, totals are computed deterministically by {@link QuoteCalculator},
 * eligibility decisions follow simple, transparent rules, and order state
 * transitions enforce the canonical TMF622 lifecycle.</p>
 */
@Service
public class CpqService {

    /** Canonical TMF622 lifecycle states. */
    private static final Set<String> VALID_STATES = Set.of(
            "acknowledged", "rejected", "pending", "held", "inProgress",
            "cancelled", "completed", "failed", "partial", "assessingCancellation",
            "pendingCancellation");

    private final DynamicResponseBuilder builder;
    private final QuoteCalculator calculator;
    private final TelcoDataFactory factory;
    private final ObjectMapper objectMapper;

    public CpqService(DynamicResponseBuilder builder,
                      QuoteCalculator calculator,
                      TelcoDataFactory factory,
                      ObjectMapper objectMapper) {
        this.builder = builder;
        this.calculator = calculator;
        this.factory = factory;
        this.objectMapper = objectMapper;
    }

    private JsonNode generateQuoteList() {
        return objectMapper.valueToTree(factory.quoteList(factory.randomCount(4, 10)));
    }


    public JsonNode calculate(QuoteRequest request) {
        Map<String, JsonNode> computed = calculator.compute(request);
        return builder.build("cpq/quote", "calculate", request, (node, bindings) -> {
            node.set("quoteItem", computed.get("quoteItem"));
            node.set("quoteTotalPrice", computed.get("quoteTotalPrice"));
            node.put("appliedTaxRate", QuoteCalculator.DEFAULT_TAX_RATE);
        });
    }

    public JsonNode validate(QuoteRequest request) {
        return builder.build("cpq/quote", "validate", request, (node, bindings) -> {
            ArrayNode issues = objectMapper.createArrayNode();
            if (request.getCustomerId() == null || request.getCustomerId().isBlank()) {
                issues.add(issue("customerId", "Customer id is mandatory"));
            }
            if (request.getQuoteItem() == null || request.getQuoteItem().isEmpty()) {
                issues.add(issue("quoteItem", "At least one quote item is required"));
            } else {
                for (int i = 0; i < request.getQuoteItem().size(); i++) {
                    var item = request.getQuoteItem().get(i);
                    if (item.getProductOfferingId() == null) {
                        issues.add(issue("quoteItem[" + i + "].productOfferingId",
                                "productOfferingId is mandatory"));
                    }
                    if (item.getQuantity() == null || item.getQuantity() < 1) {
                        issues.add(issue("quoteItem[" + i + "].quantity",
                                "quantity must be >= 1"));
                    }
                }
            }
            node.set("issues", issues);
            node.put("valid", issues.isEmpty());
        });
    }

    public JsonNode evaluateEligibility(EligibilityRequest request) {
        return builder.build("cpq/quote", "eligibility", request, (node, bindings) -> {
            ArrayNode list = objectMapper.createArrayNode();
            for (String offeringId : request.getProductOfferingIds()) {
                ObjectNode result = objectMapper.createObjectNode();
                result.put("productOfferingId", offeringId);

                if (request.getCustomerAge() != null && request.getCustomerAge() < 18) {
                    result.put("eligible", false);
                    result.put("reason", "Customer is under 18 — minimum age requirement not met");
                    result.put("code", "AGE-RESTRICTION");
                } else if ("CHURNED".equalsIgnoreCase(request.getCustomerStatus())) {
                    result.put("eligible", false);
                    result.put("reason", "Customer is in CHURNED state and must re-onboard");
                    result.put("code", "CUSTOMER-CHURNED");
                } else if (Boolean.FALSE.equals(request.getDocumentAttached())) {
                    result.put("eligible", false);
                    result.put("reason", "Identity document is required for this offering");
                    result.put("code", "DOCUMENT-MISSING");
                } else {
                    result.put("eligible", true);
                    result.put("reason", "All checks passed");
                    result.put("code", "ELIGIBLE");
                }
                result.put("@type", "EligibilityResultItem");
                list.add(result);
            }
            node.set("eligibility", list);
        });
    }

    public JsonNode listQuotes(String state, String customerId) {
        JsonNode all = generateQuoteList();
        return filterArray(all, node ->
                matches(node, "state", state)
                        && relatedPartyMatches(node, customerId));
    }

    public JsonNode getQuote(String id) {
        return findById(listQuotes(null, null), "Quote", id);
    }

    public JsonNode createDraftQuote(QuoteRequest request) {
        Map<String, JsonNode> computed = calculator.compute(request);
        return builder.build("cpq/quote", "calculate", request, (node, bindings) -> {
            node.put("state", "inProgress");
            node.set("quoteItem", computed.get("quoteItem"));
            node.set("quoteTotalPrice", computed.get("quoteTotalPrice"));
            node.put("appliedTaxRate", QuoteCalculator.DEFAULT_TAX_RATE);
        });
    }

    public JsonNode acceptQuote(String id, String reason) {
        return updateQuoteState(id, "accepted", reason == null ? "Customer accepted the quote" : reason);
    }

    public JsonNode rejectQuote(String id, String reason) {
        return updateQuoteState(id, "rejected", reason == null ? "Customer rejected the quote" : reason);
    }

    public JsonNode updateQuoteState(String id, String state, String reason) {
        java.util.Set<String> validStates = java.util.Set.of(
                "inProgress", "approved", "pending", "rejected", "accepted", "cancelled", "expired");
        if (state == null || !validStates.contains(state)) {
            throw new IllegalArgumentException("Invalid TMF648 quote state: " + state
                    + ". Allowed: " + validStates);
        }
        ObjectNode existing = (ObjectNode) findById(listQuotes(null, null), "Quote", id);
        existing.put("state", state);
        existing.put("stateChangeDate", java.time.OffsetDateTime.now().toString());
        if (reason != null) {
            existing.put("stateReason", reason);
        }
        return existing;
    }


    public JsonNode createOrder(ProductOrderRequest request) {
        // Build line items + totals using the same calculator
        QuoteRequest quoteEquivalent = QuoteRequest.builder()
                .customerId(request.getCustomerId())
                .customerName(request.getCustomerName())
                .channel(request.getChannel())
                .currency("TRY")
                .quoteItem(request.getProductOrderItem())
                .build();
        Map<String, JsonNode> computed = calculator.compute(quoteEquivalent);

        return builder.build("cpq/order", "create", request, (node, bindings) -> {
            // Rename quoteItem -> productOrderItem to fit TMF622
            ArrayNode items = (ArrayNode) computed.get("quoteItem");
            // Replace the @type field on each
            for (JsonNode item : items) {
                if (item instanceof ObjectNode obj) {
                    obj.put("@type", "ProductOrderItem");
                }
            }
            node.set("productOrderItem", items);
            node.set("orderTotalPrice", computed.get("quoteTotalPrice"));
            node.put("appliedTaxRate", QuoteCalculator.DEFAULT_TAX_RATE);
        });
    }

    public JsonNode listOrders(String state, String customerId, String category) {
        JsonNode all = builder.build("cpq/order", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "state", state)
                        && matches(node, "category", category)
                        && relatedPartyMatches(node, customerId));
    }

    public JsonNode getOrder(String id) {
        return findById(listOrders(null, null, null), "ProductOrder", id);
    }

    public JsonNode updateOrderState(String id, OrderStateUpdateRequest request) {
        ObjectNode existing = (ObjectNode) findById(listOrders(null, null, null), "ProductOrder", id);
        String target = request.getState();
        if (target == null || !VALID_STATES.contains(target)) {
            throw new IllegalArgumentException("Invalid TMF622 state: " + target);
        }
        existing.put("state", target);
        existing.put("stateChangeDate", java.time.OffsetDateTime.now().toString());
        if (request.getCancellationReason() != null) {
            existing.put("cancellationReason", request.getCancellationReason());
        }
        if (request.getReason() != null) {
            existing.put("stateReason", request.getReason());
        }
        return existing;
    }

    public JsonNode cancelOrder(String id, String reason) {
        return updateOrderState(id, OrderStateUpdateRequest.builder()
                .state("cancelled")
                .cancellationReason(reason == null ? "Cancelled by customer request" : reason)
                .build());
    }

    public JsonNode assignCustomerToOrder(String id, String customerId, String customerName) {
        ObjectNode existing = (ObjectNode) findById(listOrders(null, null, null), "ProductOrder", id);
        ArrayNode parties = existing.has("relatedParty") && existing.get("relatedParty").isArray()
                ? (ArrayNode) existing.get("relatedParty")
                : existing.putArray("relatedParty");
        boolean replaced = false;
        for (JsonNode rp : parties) {
            if ("Customer".equals(rp.path("role").asText())) {
                ((ObjectNode) rp).put("id", customerId);
                if (customerName != null) ((ObjectNode) rp).put("name", customerName);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            ObjectNode added = parties.addObject();
            added.put("id", customerId);
            added.put("name", customerName == null ? "Anonymous Customer" : customerName);
            added.put("role", "Customer");
            added.put("@type", "RelatedParty");
        }
        existing.put("stateChangeDate", java.time.OffsetDateTime.now().toString());
        return existing;
    }

    public JsonNode updateShipmentAddress(String id, Map<String, Object> address) {
        ObjectNode existing = (ObjectNode) findById(listOrders(null, null, null), "ProductOrder", id);
        ObjectNode shipment = existing.has("shipment") && existing.get("shipment").isObject()
                ? (ObjectNode) existing.get("shipment")
                : existing.putObject("shipment");
        shipment.put("@type", "Shipment");
        shipment.put("updatedAt", java.time.OffsetDateTime.now().toString());
        address.forEach((k, v) -> shipment.set(k, objectMapper.valueToTree(v)));
        return existing;
    }

    public JsonNode searchOrders(Map<String, Object> criteria) {
        String state = stringOrNull(criteria, "state");
        String customerId = stringOrNull(criteria, "customerId");
        String category = stringOrNull(criteria, "category");
        String fromDateStr = stringOrNull(criteria, "fromDate");
        String toDateStr = stringOrNull(criteria, "toDate");
        java.time.LocalDate from = parseDateSafe(fromDateStr);
        java.time.LocalDate to = parseDateSafe(toDateStr);

        JsonNode all = builder.build("cpq/order", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "state", state)
                        && matches(node, "category", category)
                        && relatedPartyMatches(node, customerId)
                        && dateWithin(node, "orderDate", from, to));
    }

    public JsonNode listAbandonedOrders(String fromDate, String toDate, String channel) {
        java.time.LocalDate from = parseDateSafe(fromDate);
        java.time.LocalDate to = parseDateSafe(toDate);
        JsonNode all = builder.build("cpq/order", "list", Map.of());
        return filterArray(all, node ->
                "acknowledged".equalsIgnoreCase(node.path("state").asText())
                        && dateWithin(node, "orderDate", from, to)
                        && (channel == null || channelMatches(node, channel)));
    }

    private boolean channelMatches(JsonNode node, String channel) {
        JsonNode channels = node.get("channel");
        if (channels == null || !channels.isArray()) return false;
        String wanted = channel.toLowerCase(Locale.ROOT);
        for (JsonNode c : channels) {
            if (c.hasNonNull("id") && c.get("id").asText().toLowerCase(Locale.ROOT).equals(wanted)) return true;
            if (c.hasNonNull("name") && c.get("name").asText().toLowerCase(Locale.ROOT).equals(wanted)) return true;
        }
        return false;
    }

    private boolean dateWithin(JsonNode node, String field, java.time.LocalDate from, java.time.LocalDate to) {
        if (from == null && to == null) return true;
        if (!node.hasNonNull(field)) return false;
        java.time.LocalDate value = parseDateSafe(node.get(field).asText());
        if (value == null) return false;
        if (from != null && value.isBefore(from)) return false;
        return to == null || !value.isAfter(to);
    }

    private java.time.LocalDate parseDateSafe(String value) {
        if (value == null || value.isBlank()) return null;
        try { return java.time.LocalDate.parse(value); }
        catch (Exception ignored) {
            try { return java.time.OffsetDateTime.parse(value).toLocalDate(); }
            catch (Exception alsoIgnored) { return null; }
        }
    }

    private String stringOrNull(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? null : String.valueOf(value);
    }


    private ObjectNode issue(String field, String message) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("field", field);
        node.put("message", message);
        node.put("@type", "ValidationIssue");
        return node;
    }

    private JsonNode filterArray(JsonNode array, java.util.function.Predicate<JsonNode> predicate) {
        if (!array.isArray()) return array;
        ArrayNode original = (ArrayNode) array;
        ArrayNode out = original.arrayNode();
        for (JsonNode element : original) {
            if (predicate.test(element)) out.add(element);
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
}
