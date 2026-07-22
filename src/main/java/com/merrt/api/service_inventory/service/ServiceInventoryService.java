package com.merrt.api.service_inventory.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * TMF640 Service Inventory + activation state machine.
 *
 * <p>Service states (canonical):
 * {@code feasibilityChecked → designed → reserved → inactive → active →
 * terminated}.</p>
 */
@Service
public class ServiceInventoryService {

    private static final Set<String> VALID_STATES = Set.of(
            "feasibilityChecked", "designed", "reserved", "inactive",
            "active", "terminated");

    private final DynamicResponseBuilder builder;

    public ServiceInventoryService(DynamicResponseBuilder builder) {
        this.builder = builder;
    }

    public JsonNode listServices(String customerId, String state, String serviceType) {
        JsonNode all = builder.build("service", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "state", state)
                        && matches(node, "serviceType", serviceType)
                        && relatedPartyMatches(node, customerId));
    }

    public JsonNode getService(String id) {
        return findById(listServices(null, null, null), "Service", id);
    }

    public JsonNode activate(String id) {
        return changeState(id, "active", "Activation completed by merrt.com.tr mock engine", true);
    }

    public JsonNode deactivate(String id, String reason) {
        return changeState(id, "inactive", reason == null
                ? "Service deactivated by operator request"
                : reason, false);
    }

    public JsonNode terminate(String id, String reason) {
        return changeState(id, "terminated", reason == null
                ? "Service terminated at end of contract"
                : reason, false);
    }

    public JsonNode changeState(String id, String state, String reason, boolean enable) {
        if (state == null || !VALID_STATES.contains(state)) {
            throw new IllegalArgumentException("Invalid TMF640 state: " + state
                    + ". Allowed: " + VALID_STATES);
        }
        ObjectNode existing = (ObjectNode) findById(listServices(null, null, null), "Service", id);
        existing.put("state", state);
        existing.put("stateReason", reason);
        existing.put("stateChangeDate", OffsetDateTime.now().toString());
        existing.put("isServiceEnabled", enable);
        if ("terminated".equals(state)) {
            existing.put("endDate", OffsetDateTime.now().toString());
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
