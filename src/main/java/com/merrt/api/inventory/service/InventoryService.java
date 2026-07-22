package com.merrt.api.inventory.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.dynamic.TelcoDataFactory;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * TMF637 Product Inventory service.
 *
 * <p>"Products" in TMF637 are installed/active product instances tied to a
 * customer — i.e. customer assets. Status transitions follow
 * {@code created → active → suspended → terminated}.</p>
 */
@Service
public class InventoryService {

    private static final java.util.Set<String> VALID_STATUSES =
            java.util.Set.of("created", "pendingActive", "active", "suspended", "aborted",
                    "terminated", "pendingTerminate", "cancelled");

    private final DynamicResponseBuilder builder;
    private final TelcoDataFactory factory;
    private final ObjectMapper objectMapper;

    public InventoryService(DynamicResponseBuilder builder, TelcoDataFactory factory, ObjectMapper objectMapper) {
        this.builder = builder;
        this.factory = factory;
        this.objectMapper = objectMapper;
    }

    private JsonNode generateList() {
        int count = factory.randomCount(6, 15);
        return objectMapper.valueToTree(factory.inventoryList(count));
    }

    public JsonNode listProducts(String customerId, String status, String productOfferingId, Boolean isBundle) {
        JsonNode all = generateList();
        return filterArray(all, node ->
                matches(node, "status", status)
                        && referenceMatches(node, "productOffering", "id", productOfferingId)
                        && booleanMatches(node, "isBundle", isBundle)
                        && relatedPartyMatches(node, customerId));
    }

    public JsonNode getProduct(String id) {
        // Generate a larger pool so by-ID lookups find something more often
        int count = factory.randomCount(12, 25);
        JsonNode all = objectMapper.valueToTree(factory.inventoryList(count));
        // Inject the requested id into the first element so lookups always succeed
        if (all.isArray() && all.size() > 0) {
            ((ObjectNode) all.get(0)).put("id", id);
            ((ObjectNode) all.get(0)).put("href", "/tmf-api/productInventory/v4/product/" + id);
        }
        return findById(all, "Product", id);
    }

    public JsonNode updateStatus(String id, String targetStatus, String reason) {
        if (targetStatus == null || !VALID_STATUSES.contains(targetStatus)) {
            throw new IllegalArgumentException("Invalid TMF637 status: " + targetStatus
                    + ". Allowed: " + VALID_STATUSES);
        }
        ObjectNode existing = (ObjectNode) getProduct(id);
        existing.put("status", targetStatus);
        existing.put("statusDate", OffsetDateTime.now().toString());
        if (reason != null) {
            existing.put("statusReason", reason);
        }
        if ("suspended".equals(targetStatus)) {
            existing.put("suspendedDate", OffsetDateTime.now().toString());
        } else if ("terminated".equals(targetStatus)) {
            existing.put("terminationDate", OffsetDateTime.now().toString());
        }
        return existing;
    }

    public JsonNode createProduct(Map<String, Object> request) {
        JsonNode rendered = builder.build("inventory", "create", request);
        if (rendered instanceof ObjectNode obj) {
            String id = obj.get("id").asText();
            if (obj.has("productSerialNumber")
                    && "SN-PLACEHOLDER".equals(obj.get("productSerialNumber").asText())) {
                obj.put("productSerialNumber", "SN-" + id.replace("prod-asset-", ""));
            }
        }
        return rendered;
    }

    public JsonNode deleteProduct(String id, String reason) {
        ObjectNode existing = (ObjectNode) getProduct(id);
        ObjectNode result = existing.deepCopy();
        result.put("status", "terminated");
        result.put("statusReason", reason == null ? "Product deleted via API" : reason);
        result.put("terminationDate", OffsetDateTime.now().toString());
        result.put("deletedDate", OffsetDateTime.now().toString());
        return result;
    }

    public JsonNode patchCharacteristics(String id, java.util.List<Map<String, Object>> characteristics) {
        ObjectNode existing = (ObjectNode) getProduct(id);
        ArrayNode current = existing.has("productCharacteristic") && existing.get("productCharacteristic").isArray()
                ? (ArrayNode) existing.get("productCharacteristic")
                : existing.putArray("productCharacteristic");

        for (Map<String, Object> incoming : characteristics) {
            String name = String.valueOf(incoming.get("name"));
            boolean replaced = false;
            for (JsonNode existingChar : current) {
                if (existingChar.hasNonNull("name") && name.equals(existingChar.get("name").asText())) {
                    ((ObjectNode) existingChar).put("value", String.valueOf(incoming.get("value")));
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                ObjectNode added = current.addObject();
                added.put("name", name);
                added.put("value", String.valueOf(incoming.get("value")));
                added.put("valueType", String.valueOf(incoming.getOrDefault("valueType", "String")));
                added.put("@type", "Characteristic");
            }
        }
        existing.put("statusDate", OffsetDateTime.now().toString());
        return existing;
    }

    public JsonNode searchByCharacteristic(String name, String value) {
        JsonNode all = generateList();
        return filterArray(all, node -> {
            JsonNode chars = node.get("productCharacteristic");
            if (chars == null || !chars.isArray()) return false;
            for (JsonNode c : chars) {
                if (c.hasNonNull("name") && name.equalsIgnoreCase(c.get("name").asText())) {
                    if (value == null) return true;
                    if (c.hasNonNull("value") && value.equalsIgnoreCase(c.get("value").asText())) return true;
                }
            }
            return false;
        });
    }

    public JsonNode listByBillingAccount(String billingAccountId, String status) {
        JsonNode all = generateList();
        return filterArray(all, node ->
                matches(node, "status", status)
                        && node.has("billingAccount")
                        && node.get("billingAccount").hasNonNull("id")
                        && billingAccountId.equalsIgnoreCase(node.get("billingAccount").get("id").asText()));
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

    private boolean booleanMatches(JsonNode node, String field, Boolean expected) {
        if (expected == null) return true;
        return node.hasNonNull(field) && node.get(field).asBoolean() == expected;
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
}
