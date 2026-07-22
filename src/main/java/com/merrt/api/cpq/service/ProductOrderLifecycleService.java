package com.merrt.api.cpq.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.dynamic.DynamicResponseBuilder;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import com.merrt.api.cpq.dto.ProductOrderRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Stateful TMF622 ProductOrder lifecycle: create → enrich → submit.
 *
 * <p>Each operation produces a deeper, more populated response. The
 * in-memory {@link OrderStore} retains the current shape between calls so
 * a single order can be observed evolving through its full state machine.</p>
 */
@Service
public class ProductOrderLifecycleService {

    private static final Set<String> VALID_STATES = Set.of(
            "acknowledged", "rejected", "pending", "held", "inProgress",
            "cancelled", "completed", "failed", "partial", "assessingCancellation",
            "pendingCancellation");

    private final DynamicResponseBuilder builder;
    private final OrderStore store;
    private final OrderAggregator aggregator;
    private final ObjectMapper objectMapper;

    public ProductOrderLifecycleService(DynamicResponseBuilder builder,
                                        OrderStore store,
                                        OrderAggregator aggregator,
                                        ObjectMapper objectMapper) {
        this.builder = builder;
        this.store = store;
        this.aggregator = aggregator;
        this.objectMapper = objectMapper;
    }

    public JsonNode initialize(ProductOrderRequest request) {
        JsonNode rendered = builder.build("cpq/order", "create", request);
        if (!(rendered instanceof ObjectNode order)) {
            throw new IllegalStateException("Expected ObjectNode for initialised order");
        }

        String orderId = order.get("id").asText();
        order.put("href", aggregator.resolveHref(orderId));

        ensurePayerFallsBackToCustomer(order, request);
        ensureUserParty(order);

        ArrayNode items = order.putArray("productOrderItem");
        String currency = pickCurrency(request);
        if (request.getProductOrderItem() != null) {
            int seq = 1;
            for (var line : request.getProductOrderItem()) {
                JsonNode lineNode = objectMapper.valueToTree(line);
                items.add(aggregator.buildProductOrderItem(lineNode, seq++, currency, request.getBillingAccountId()));
            }
        }
        order.set("orderTotalPrice", aggregator.aggregateOrderTotals(items, currency));
        order.set("externalId", aggregator.buildExternalIds(orderId));
        order.set("note", aggregator.buildSystemNotes(orderId, currentClient(), false));
        order.set("fulfillmentExecutionDetail", aggregator.buildFulfillmentExecutionDetail(false));
        order.put("@type", "ProductOrder");

        store.put(orderId, order);
        return order;
    }

    public JsonNode enrich(String orderId, Map<String, Object> patch) {
        ObjectNode order = loadOrSynthesize(orderId);
        ObjectNode payload = patch == null || patch.isEmpty()
                ? objectMapper.createObjectNode()
                : (ObjectNode) objectMapper.valueToTree(patch);

        applyDirectFieldMerges(order, payload);
        mergeRelatedParty(order, payload.get("relatedParty"));
        mergePlace(order, payload.get("place"));
        mergeOrderItems(order, payload, orderId);
        mergeNotes(order, payload.get("note"));
        mergeAttachments(order, payload.get("attachment"));
        applyStateTransition(order, payload);

        String currency = currencyOf(order);
        ArrayNode items = (ArrayNode) order.get("productOrderItem");
        order.set("orderTotalPrice", aggregator.aggregateOrderTotals(items, currency));
        order.put("stateChangeDate", OffsetDateTime.now().toString());
        order.put("@type", "ProductOrder");

        store.put(orderId, order);
        return order;
    }

    public JsonNode submit(String orderId, String submittedBy) {
        ObjectNode order = loadOrSynthesize(orderId);
        order.put("state", "inProgress");
        order.put("stateChangeDate", OffsetDateTime.now().toString());
        order.put("submittedDate", OffsetDateTime.now().toString());
        order.put("submittedBy", submittedBy == null ? currentClient() : submittedBy);

        for (JsonNode item : order.path("productOrderItem")) {
            if (item instanceof ObjectNode itemNode) {
                itemNode.put("state", "inProgress");
            }
        }

        ArrayNode items = (ArrayNode) order.get("productOrderItem");
        order.set("orderTotalPrice", aggregator.aggregateOrderTotals(items, currencyOf(order)));
        order.set("fulfillmentExecutionDetail", aggregator.buildFulfillmentExecutionDetail(true));
        ArrayNode notes = aggregator.buildSystemNotes(orderId, currentClient(), true);
        order.set("note", notes);
        order.set("attachment", aggregator.buildAttachments(orderId));
        order.set("externalId", aggregator.buildExternalIds(orderId));
        order.put("@type", "ProductOrder");

        store.put(orderId, order);
        return order;
    }

    public JsonNode retrieve(String orderId) {
        return store.get(orderId)
                .map(JsonNode.class::cast)
                .orElseGet(() -> findFromCorpus(orderId).orElseThrow(
                        () -> new MockResourceNotFoundException("ProductOrder", orderId)));
    }

    private ObjectNode loadOrSynthesize(String orderId) {
        return store.getOrCompute(orderId, () -> {
            ObjectNode fromCorpus = findFromCorpus(orderId).orElse(null);
            if (fromCorpus != null) {
                String currency = currencyOf(fromCorpus);
                ArrayNode items = fromCorpus.has("productOrderItem") && fromCorpus.get("productOrderItem").isArray()
                        ? (ArrayNode) fromCorpus.get("productOrderItem")
                        : fromCorpus.putArray("productOrderItem");
                fromCorpus.set("orderTotalPrice", aggregator.aggregateOrderTotals(items, currency));
                if (!fromCorpus.has("externalId") || !fromCorpus.get("externalId").isArray()
                        || fromCorpus.get("externalId").isEmpty()) {
                    fromCorpus.set("externalId", aggregator.buildExternalIds(orderId));
                }
                if (!fromCorpus.has("note") || !fromCorpus.get("note").isArray()
                        || fromCorpus.get("note").isEmpty()) {
                    fromCorpus.set("note", aggregator.buildSystemNotes(orderId, currentClient(), false));
                }
                return fromCorpus;
            }
            throw new MockResourceNotFoundException("ProductOrder", orderId);
        });
    }

    private java.util.Optional<ObjectNode> findFromCorpus(String orderId) {
        JsonNode all = builder.provider().loadSuccess("cpq/order", "list");
        if (all.isArray()) {
            for (JsonNode order : all) {
                if (orderId.equals(order.path("id").asText())) {
                    return java.util.Optional.of((ObjectNode) order.deepCopy());
                }
            }
        }
        return java.util.Optional.empty();
    }

    private void applyDirectFieldMerges(ObjectNode order, ObjectNode patch) {
        Set<String> simpleFields = Set.of(
                "category", "description", "priority", "notificationContact",
                "requestedStartDate", "requestedCompletionDate",
                "billingAccount", "channel", "agreement", "quote",
                "productOfferingQualification", "payment");
        for (String field : simpleFields) {
            if (patch.has(field) && !patch.get(field).isNull()) {
                order.set(field, patch.get(field));
            }
        }
    }

    private void mergeRelatedParty(ObjectNode order, JsonNode incoming) {
        if (incoming == null || !incoming.isArray()) return;
        ArrayNode current = order.has("relatedParty") && order.get("relatedParty").isArray()
                ? (ArrayNode) order.get("relatedParty")
                : order.putArray("relatedParty");
        for (JsonNode rp : incoming) {
            String role = rp.path("role").asText("RelatedParty");
            boolean replaced = false;
            for (int i = 0; i < current.size(); i++) {
                if (role.equalsIgnoreCase(current.get(i).path("role").asText())) {
                    current.set(i, rp.deepCopy());
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                current.add(rp.deepCopy());
            }
        }
    }

    private void mergePlace(ObjectNode order, JsonNode incoming) {
        if (incoming == null) return;
        if (incoming.isArray()) {
            order.set("place", incoming.deepCopy());
        } else if (incoming.isObject()) {
            ArrayNode array = order.putArray("place");
            array.add(incoming.deepCopy());
        }
    }

    private void mergeOrderItems(ObjectNode order, ObjectNode patch, String orderId) {
        JsonNode incoming = patch.get("productOrderItem");
        if (incoming == null || !incoming.isArray() || incoming.isEmpty()) return;
        String currency = patch.has("currency") && !patch.get("currency").isNull()
                ? patch.get("currency").asText()
                : currencyOf(order);
        String billingAccountId = order.path("billingAccount").path("id").asText(null);

        ArrayNode rebuilt = objectMapper.createArrayNode();
        int seq = 1;
        for (JsonNode item : incoming) {
            rebuilt.add(aggregator.buildProductOrderItem(item, seq++, currency, billingAccountId));
        }
        order.set("productOrderItem", rebuilt);
    }

    private void mergeNotes(ObjectNode order, JsonNode incoming) {
        if (incoming == null || !incoming.isArray()) return;
        ArrayNode notes = order.has("note") && order.get("note").isArray()
                ? (ArrayNode) order.get("note")
                : order.putArray("note");
        for (JsonNode note : incoming) {
            ObjectNode copy = (ObjectNode) note.deepCopy();
            if (!copy.has("id")) {
                copy.put("id", "note-" + java.util.UUID.randomUUID().toString().substring(0, 8));
            }
            if (!copy.has("date")) {
                copy.put("date", OffsetDateTime.now().toString());
            }
            if (!copy.has("@type")) copy.put("@type", "Note");
            notes.add(copy);
        }
    }

    private void mergeAttachments(ObjectNode order, JsonNode incoming) {
        if (incoming == null || !incoming.isArray()) return;
        ArrayNode attachments = order.has("attachment") && order.get("attachment").isArray()
                ? (ArrayNode) order.get("attachment")
                : order.putArray("attachment");
        for (JsonNode att : incoming) {
            ObjectNode copy = (ObjectNode) att.deepCopy();
            if (!copy.has("id")) {
                copy.put("id", "att-" + java.util.UUID.randomUUID().toString().substring(0, 8));
            }
            if (!copy.has("@type")) copy.put("@type", "Attachment");
            attachments.add(copy);
        }
    }

    private void applyStateTransition(ObjectNode order, ObjectNode patch) {
        if (!patch.has("state") || patch.get("state").isNull()) return;
        String target = patch.get("state").asText();
        if (!VALID_STATES.contains(target)) {
            throw new IllegalArgumentException("Invalid TMF622 state: " + target
                    + ". Allowed: " + VALID_STATES);
        }
        order.put("state", target);
        if (patch.has("stateReason") && !patch.get("stateReason").isNull()) {
            order.put("stateReason", patch.get("stateReason").asText());
        }
    }

    private void ensurePayerFallsBackToCustomer(ObjectNode order, ProductOrderRequest request) {
        ArrayNode parties = (ArrayNode) order.get("relatedParty");
        if (parties == null) return;
        for (JsonNode rp : parties) {
            if ("Payer".equalsIgnoreCase(rp.path("role").asText())) {
                ObjectNode payer = (ObjectNode) rp;
                if (!payer.hasNonNull("id") || payer.get("id").asText().isEmpty()) {
                    payer.put("id", request.getCustomerId());
                }
                if (!payer.hasNonNull("name") || payer.get("name").asText().isEmpty()) {
                    payer.put("name", request.getCustomerName() == null
                            ? "Anonymous Customer" : request.getCustomerName());
                }
            }
        }
    }

    private void ensureUserParty(ObjectNode order) {
        String currentClient = currentClient();
        ArrayNode parties = (ArrayNode) order.get("relatedParty");
        if (parties == null) return;
        for (JsonNode rp : parties) {
            if ("User".equalsIgnoreCase(rp.path("role").asText())) {
                ObjectNode user = (ObjectNode) rp;
                user.put("id", currentClient);
                user.put("name", "API client: " + currentClient);
            }
        }
    }

    private String currentClient() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            return "sandbox-anonymous";
        }
        return authentication.getName();
    }

    private String pickCurrency(ProductOrderRequest request) {
        if (request == null) return "TRY";
        return "TRY";
    }

    private String currencyOf(ObjectNode order) {
        for (JsonNode total : order.path("orderTotalPrice")) {
            JsonNode price = total.path("price");
            if (price.hasNonNull("unit")) return price.get("unit").asText("TRY");
        }
        for (JsonNode item : order.path("productOrderItem")) {
            for (JsonNode price : item.path("itemPrice")) {
                JsonNode unit = price.path("price").path("dutyFreeAmount").path("unit");
                if (unit.isTextual()) return unit.asText("TRY");
            }
        }
        return "TRY";
    }

    public String resolveCurrentClient() {
        return currentClient();
    }
}
