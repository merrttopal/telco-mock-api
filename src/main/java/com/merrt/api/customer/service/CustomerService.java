package com.merrt.api.customer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.dynamic.TelcoDataFactory;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import com.merrt.api.customer.dto.CustomerCreateRequest;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;

/**
 * TMF629 Customer Management service.
 */
@Service
public class CustomerService {

    private final DynamicResponseBuilder builder;
    private final TelcoDataFactory factory;
    private final ObjectMapper objectMapper;

    public CustomerService(DynamicResponseBuilder builder, TelcoDataFactory factory, ObjectMapper objectMapper) {
        this.builder = builder;
        this.factory = factory;
        this.objectMapper = objectMapper;
    }

    private JsonNode generateList() {
        int count = factory.randomCount(5, 12);
        return objectMapper.valueToTree(factory.customerList(count));
    }

    public JsonNode createCustomer(CustomerCreateRequest request) {
        return builder.build("customer", "create", request);
    }

    public JsonNode listCustomers(String status, String segment, String country, String search) {
        JsonNode all = generateList();
        String needle = search == null ? null : search.toLowerCase(Locale.ROOT);
        return filterArray(all, node ->
                matches(node, "status", status)
                        && matches(node, "segment", segment)
                        && matches(node, "country", country)
                        && (needle == null || nameContains(node, needle) || emailContains(node, needle)));
    }

    public JsonNode getCustomer(String id) {
        JsonNode all = generateList();
        if (all.isArray() && all.size() > 0) {
            ((ObjectNode) all.get(0)).put("id", id);
            ((ObjectNode) all.get(0)).put("href", "/tmf-api/customerManagement/v4/customer/" + id);
        }
        return findById(all, "Customer", id);
    }

    public JsonNode patchCustomer(String id, Map<String, Object> patch) {
        ObjectNode existing = (ObjectNode) getCustomer(id);
        if (patch != null && !patch.isEmpty()) {
            JsonNode patchTree = objectMapper.valueToTree(patch);
            patchTree.fields().forEachRemaining(entry -> existing.set(entry.getKey(), entry.getValue()));
        }
        existing.put("lastUpdate", OffsetDateTime.now().toString());
        existing.put("statusReason", "Updated via merrt.com.tr mock engine");
        return existing;
    }

    public JsonNode deleteCustomer(String id, String reason) {
        ObjectNode existing = (ObjectNode) getCustomer(id);
        ObjectNode result = existing.deepCopy();
        result.put("status", "CHURNED");
        result.put("statusReason", reason == null ? "Customer deleted via API" : reason);
        result.put("deletedDate", OffsetDateTime.now().toString());
        result.put("lastUpdate", OffsetDateTime.now().toString());
        return result;
    }

    public JsonNode addContactMedium(String id, Map<String, Object> contact) {
        ObjectNode existing = (ObjectNode) getCustomer(id);
        com.fasterxml.jackson.databind.node.ArrayNode contacts =
                existing.has("contactMedium") && existing.get("contactMedium").isArray()
                        ? (com.fasterxml.jackson.databind.node.ArrayNode) existing.get("contactMedium")
                        : existing.putArray("contactMedium");
        ObjectNode added = contacts.addObject();
        contact.forEach((k, v) -> added.set(k, objectMapper.valueToTree(v)));
        if (!added.has("@type")) added.put("@type", "ContactMedium");
        existing.put("lastUpdate", OffsetDateTime.now().toString());
        return existing;
    }

    public JsonNode searchByContactMedium(String email, String phone) {
        JsonNode all = generateList();
        return filterArray(all, node -> {
            JsonNode contacts = node.get("contactMedium");
            if (contacts == null || !contacts.isArray()) return false;
            for (JsonNode contact : contacts) {
                JsonNode characteristic = contact.get("characteristic");
                if (characteristic == null) continue;
                if (email != null && characteristic.hasNonNull("emailAddress")
                        && email.equalsIgnoreCase(characteristic.get("emailAddress").asText())) return true;
                if (phone != null && characteristic.hasNonNull("phoneNumber")
                        && phone.equalsIgnoreCase(characteristic.get("phoneNumber").asText())) return true;
            }
            return false;
        });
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

    private boolean nameContains(JsonNode node, String needle) {
        if (!node.hasNonNull("name")) return false;
        return node.get("name").asText().toLowerCase(Locale.ROOT).contains(needle);
    }

    private boolean emailContains(JsonNode node, String needle) {
        JsonNode contacts = node.get("contactMedium");
        if (contacts == null || !contacts.isArray()) return false;
        for (JsonNode contact : contacts) {
            JsonNode characteristic = contact.get("characteristic");
            if (characteristic != null && characteristic.hasNonNull("emailAddress")
                    && characteristic.get("emailAddress").asText().toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
