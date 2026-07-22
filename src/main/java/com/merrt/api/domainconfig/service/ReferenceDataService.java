package com.merrt.api.domainconfig.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lookup-table service for reference data — payment methods, currencies,
 * countries, channels, market segments, document types.
 *
 * <p>Each {@code type} maps 1-to-1 onto a JSON file under
 * {@code mocks/domainconfig/}. Unknown types yield a TMF 404.</p>
 */
@Service
public class ReferenceDataService {

    private static final Set<String> SUPPORTED_TYPES = Set.of(
            "paymentMethod", "currency", "country", "channel",
            "marketSegment", "documentType");

    private final DynamicResponseBuilder builder;

    public ReferenceDataService(DynamicResponseBuilder builder) {
        this.builder = builder;
    }

    public JsonNode list(String type, String code, Boolean activeOnly) {
        validateType(type);
        JsonNode all = builder.build("domainconfig", type, Map.of());
        return filterArray(all, node ->
                matches(node, "code", code)
                        && (activeOnly == null || !activeOnly || (node.hasNonNull("isActive") && node.get("isActive").asBoolean())));
    }

    public JsonNode get(String type, String id) {
        validateType(type);
        JsonNode all = builder.build("domainconfig", type, Map.of());
        if (all.isArray()) {
            for (JsonNode element : all) {
                if ((element.hasNonNull("id") && id.equalsIgnoreCase(element.get("id").asText()))
                        || (element.hasNonNull("code") && id.equalsIgnoreCase(element.get("code").asText()))) {
                    return element;
                }
            }
        }
        throw new MockResourceNotFoundException("ReferenceData(" + type + ")", id);
    }

    public Map<String, Object> catalog() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String type : SUPPORTED_TYPES) {
            JsonNode all = builder.build("domainconfig", type, Map.of());
            result.put(type, Map.of(
                    "count", all.size(),
                    "path", "/tmf-api/referenceData/v1/" + type
            ));
        }
        return result;
    }

    private void validateType(String type) {
        if (!SUPPORTED_TYPES.contains(type)) {
            throw new IllegalArgumentException("Unknown reference data type: " + type
                    + ". Supported types: " + SUPPORTED_TYPES);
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

    private boolean matches(JsonNode node, String field, String expected) {
        if (expected == null || expected.isBlank()) return true;
        return node.hasNonNull(field)
                && node.get(field).asText().toLowerCase(Locale.ROOT)
                        .equals(expected.toLowerCase(Locale.ROOT));
    }
}
