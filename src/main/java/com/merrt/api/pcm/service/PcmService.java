package com.merrt.api.pcm.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.dynamic.TelcoDataFactory;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

/**
 * Service layer for TMF620 Product Catalog Management.
 *
 * <p>Loads JSON templates from {@code mocks/pcm/*}, applies dynamic
 * placeholder substitution (e.g. {@code {{__now}}}) and supports
 * lightweight filtering by query parameters.</p>
 */
@Service
public class PcmService {

    private final DynamicResponseBuilder builder;
    private final TelcoDataFactory factory;
    private final ObjectMapper objectMapper;

    public PcmService(DynamicResponseBuilder builder, TelcoDataFactory factory, ObjectMapper objectMapper) {
        this.builder = builder;
        this.factory = factory;
        this.objectMapper = objectMapper;
    }

    private JsonNode generateOfferingList() {
        return objectMapper.valueToTree(factory.productOfferingList(factory.randomCount(10, 20)));
    }


    public JsonNode listCatalogs(String lifecycleStatus, String catalogType) {
        JsonNode all = builder.build("pcm/catalog", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "lifecycleStatus", lifecycleStatus)
                        && matches(node, "catalogType", catalogType));
    }

    public JsonNode getCatalog(String id) {
        return findById(listCatalogs(null, null), "Catalog", id);
    }


    public JsonNode listCategories(String lifecycleStatus, String parentId) {
        JsonNode all = builder.build("pcm/category", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "lifecycleStatus", lifecycleStatus)
                        && matches(node, "parentId", parentId));
    }

    public JsonNode getCategory(String id) {
        return findById(listCategories(null, null), "Category", id);
    }


    public JsonNode listProductOfferings(String lifecycleStatus, String categoryId,
                                         String marketSegmentId, Boolean isBundle) {
        JsonNode all = generateOfferingList();
        return filterArray(all, node ->
                matches(node, "lifecycleStatus", lifecycleStatus)
                        && referenceMatches(node, "category", categoryId)
                        && referenceMatches(node, "marketSegment", marketSegmentId)
                        && booleanMatches(node, "isBundle", isBundle));
    }

    public JsonNode getProductOffering(String id) {
        return findById(listProductOfferings(null, null, null, null), "ProductOffering", id);
    }


    public JsonNode listProductSpecifications(String lifecycleStatus, String brand) {
        JsonNode all = builder.build("pcm/productSpecification", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "lifecycleStatus", lifecycleStatus)
                        && matches(node, "brand", brand));
    }

    public JsonNode getProductSpecification(String id) {
        return findById(listProductSpecifications(null, null), "ProductSpecification", id);
    }


    public JsonNode listProductOfferingPrices(String lifecycleStatus, String priceType) {
        JsonNode all = builder.build("pcm/productOfferingPrice", "list", Map.of());
        return filterArray(all, node ->
                matches(node, "lifecycleStatus", lifecycleStatus)
                        && matches(node, "priceType", priceType));
    }

    public JsonNode getProductOfferingPrice(String id) {
        return findById(listProductOfferingPrices(null, null), "ProductOfferingPrice", id);
    }


    private JsonNode filterArray(JsonNode array, java.util.function.Predicate<JsonNode> predicate) {
        if (!array.isArray()) {
            return array;
        }
        ArrayNode original = (ArrayNode) array;
        ArrayNode out = original.arrayNode();
        for (JsonNode element : original) {
            if (predicate.test(element)) {
                out.add(element);
            }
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

    /**
     * Reference-array filter: returns true if the {@code referenceField} array
     * on {@code node} contains an element whose {@code id} equals {@code expectedId},
     * or if {@code expectedId} is null/blank.
     */
    private boolean referenceMatches(JsonNode node, String referenceField, String expectedId) {
        if (expectedId == null || expectedId.isBlank()) return true;
        JsonNode refs = node.get(referenceField);
        if (refs == null || !refs.isArray()) return false;
        String wanted = expectedId.toLowerCase(Locale.ROOT);
        for (JsonNode ref : refs) {
            if (ref.hasNonNull("id") && ref.get("id").asText().toLowerCase(Locale.ROOT).equals(wanted)) {
                return true;
            }
        }
        return false;
    }
}
