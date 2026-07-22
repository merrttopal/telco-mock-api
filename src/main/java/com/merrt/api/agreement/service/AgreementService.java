package com.merrt.api.agreement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.agreement.dto.AgreementCreateRequest;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * TMF651 Agreement Management service.
 *
 * <p>Computes {@code agreementPeriod.endDateTime} from the requested
 * {@code termMonths} (default 12 months) and embeds the supplied
 * {@code productOfferingIds} as {@code agreementItem[]} entries with
 * lookup against PCM mock catalog.</p>
 */
@Service
public class AgreementService {

    private static final Set<String> VALID_STATES = Set.of(
            "initialized", "approved", "active", "rejected", "cancelled",
            "terminated", "expired", "pendingRenewal", "retired");

    private final DynamicResponseBuilder builder;
    private final ObjectMapper objectMapper;

    public AgreementService(DynamicResponseBuilder builder, ObjectMapper objectMapper) {
        this.builder = builder;
        this.objectMapper = objectMapper;
    }

    public JsonNode create(AgreementCreateRequest request) {
        return builder.build("agreement", "create", request, (node, bindings) -> {
            int term = request.getTermMonths() == null ? 12 : request.getTermMonths();
            OffsetDateTime start = OffsetDateTime.now();
            OffsetDateTime end = start.plusMonths(term);
            ObjectNode period = (ObjectNode) node.get("agreementPeriod");
            period.put("endDateTime", end.toString());
            node.put("appliedTermMonths", term);

            // Embed agreementItem[] from productOfferingIds + PCM lookup
            ArrayNode items = objectMapper.createArrayNode();
            JsonNode offerings = builder.provider().loadSuccess("pcm/productOffering", "list");
            for (String offeringId : request.getProductOfferingIds()) {
                String name = offeringId;
                if (offerings.isArray()) {
                    for (JsonNode offering : offerings) {
                        if (offering.hasNonNull("id") && offeringId.equals(offering.get("id").asText())) {
                            name = offering.get("name").asText();
                            break;
                        }
                    }
                }
                ObjectNode item = objectMapper.createObjectNode();
                ObjectNode productRef = objectMapper.createObjectNode();
                productRef.put("id", offeringId);
                productRef.put("name", name);
                productRef.put("@type", "ProductRef");
                productRef.put("@referredType", "ProductOffering");
                item.set("product", productRef);
                item.put("@type", "AgreementItem");
                items.add(item);
            }
            node.set("agreementItem", items);
        });
    }

    public JsonNode list(String customerId, String status, String agreementType) {
        JsonNode all = builder.build("agreement", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "status", status)
                        && matches(node, "agreementType", agreementType)
                        && engagedPartyMatches(node, customerId));
    }

    public JsonNode get(String id) {
        return findById(list(null, null, null), "Agreement", id);
    }

    public JsonNode patchState(String id, String state, String reason) {
        if (state == null || !VALID_STATES.contains(state)) {
            throw new IllegalArgumentException("Invalid TMF651 state: " + state
                    + ". Allowed: " + VALID_STATES);
        }
        ObjectNode existing = (ObjectNode) findById(list(null, null, null), "Agreement", id);
        existing.put("status", state);
        existing.put("statusChangeDate", OffsetDateTime.now().toString());
        if (reason != null) {
            existing.put("statusReason", reason);
        }
        return existing;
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

    private boolean engagedPartyMatches(JsonNode node, String customerId) {
        if (customerId == null || customerId.isBlank()) return true;
        JsonNode parties = node.get("engagedParty");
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
