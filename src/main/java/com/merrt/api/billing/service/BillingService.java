package com.merrt.api.billing.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

/**
 * Billing service backing TMF666 BillingAccount + TMF678 CustomerBill.
 */
@Service
public class BillingService {

    private final DynamicResponseBuilder builder;

    public BillingService(DynamicResponseBuilder builder) {
        this.builder = builder;
    }


    public JsonNode listAccounts(String customerId, String state, String accountType) {
        JsonNode all = builder.build("billing/account", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "state", state)
                        && matches(node, "accountType", accountType)
                        && relatedPartyMatches(node, customerId));
    }

    public JsonNode getAccount(String id) {
        return findById(listAccounts(null, null, null), "BillingAccount", id);
    }


    public JsonNode listBills(String customerId, String state, String fromDate, String toDate) {
        JsonNode all = builder.build("billing/bill", "list", Map.of());
        LocalDate fromParsed = parseDate(fromDate);
        LocalDate toParsed = parseDate(toDate);
        return filterArray(all, node ->
                matches(node, "state", state)
                        && relatedPartyMatches(node, customerId)
                        && dateWithin(node, "billDate", fromParsed, toParsed));
    }

    public JsonNode getBill(String id) {
        return findById(listBills(null, null, null, null), "CustomerBill", id);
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

    private boolean dateWithin(JsonNode node, String field, LocalDate from, LocalDate to) {
        if (from == null && to == null) return true;
        if (!node.hasNonNull(field)) return false;
        LocalDate value = parseDate(node.get(field).asText());
        if (value == null) return false;
        if (from != null && value.isBefore(from)) return false;
        return to == null || !value.isAfter(to);
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (Exception ignored) {
            try {
                return java.time.OffsetDateTime.parse(value).toLocalDate();
            } catch (Exception alsoIgnored) {
                return null;
            }
        }
    }
}
