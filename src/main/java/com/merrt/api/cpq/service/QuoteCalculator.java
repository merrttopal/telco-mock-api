package com.merrt.api.cpq.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.mock.JsonMockProvider;
import com.merrt.api.cpq.dto.QuoteItemRequest;
import com.merrt.api.cpq.dto.QuoteRequest;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dynamic CPQ price calculator.
 *
 * <p>Given a {@link QuoteRequest} it:</p>
 * <ol>
 *   <li>Resolves each item's unit price by looking it up in the PCM mock corpus
 *       ({@code mocks/pcm/productOffering/list.json} + {@code productOfferingPrice/list.json}).</li>
 *   <li>Applies any per-line discount percentage and override unit price.</li>
 *   <li>Computes line totals, sums them into recurring and one-time subtotals,
 *       and applies a configurable tax rate (default 20%).</li>
 *   <li>Returns an enriched {@code quoteItem[]} array and a
 *       {@code quoteTotalPrice[]} array suitable for direct injection into the
 *       TMF648 response template.</li>
 * </ol>
 *
 * <p>This computation pattern mirrors the canonical CPQ flow used in real
 * BSS systems: line iteration → enrichment from catalog → discount →
 * tax → totals — but with no proprietary fields or hardcoded operator
 * values.</p>
 */
@Component
public class QuoteCalculator {

    /** Default VAT-style rate applied when no tax override is supplied. */
    public static final BigDecimal DEFAULT_TAX_RATE = new BigDecimal("0.20");
    private static final int SCALE = 2;

    private final JsonMockProvider mockProvider;
    private final ObjectMapper objectMapper;

    public QuoteCalculator(JsonMockProvider mockProvider, ObjectMapper objectMapper) {
        this.mockProvider = mockProvider;
        this.objectMapper = objectMapper;
    }

    /**
     * Compute line items and totals for the given quote request.
     *
     * @return a map with two keys:
     *   <ul>
     *     <li>{@code quoteItem}: {@link ArrayNode} of TMF648-shaped line items</li>
     *     <li>{@code quoteTotalPrice}: {@link ArrayNode} of recurring + oneTime + tax + grand totals</li>
     *   </ul>
     */
    public Map<String, JsonNode> compute(QuoteRequest request) {
        ArrayNode items = objectMapper.createArrayNode();

        BigDecimal recurringSubtotal = BigDecimal.ZERO;
        BigDecimal oneTimeSubtotal = BigDecimal.ZERO;
        String currency = request.getCurrency() == null || request.getCurrency().isBlank()
                ? "TRY"
                : request.getCurrency();

        int seq = 1;
        for (QuoteItemRequest line : request.getQuoteItem()) {
            CatalogLookup lookup = lookup(line.getProductOfferingId());

            BigDecimal unit = line.getOverrideUnitPrice() != null
                    ? line.getOverrideUnitPrice()
                    : lookup.unitPrice;
            BigDecimal qty = BigDecimal.valueOf(line.getQuantity());
            BigDecimal grossLine = unit.multiply(qty);

            BigDecimal discountPct = line.getDiscountPercentage() == null
                    ? BigDecimal.ZERO
                    : line.getDiscountPercentage();
            BigDecimal discountAmount = grossLine
                    .multiply(discountPct)
                    .divide(BigDecimal.valueOf(100), SCALE, RoundingMode.HALF_UP);
            BigDecimal netLine = grossLine.subtract(discountAmount).setScale(SCALE, RoundingMode.HALF_UP);

            ObjectNode itemNode = objectMapper.createObjectNode();
            itemNode.put("id", String.valueOf(seq++));
            itemNode.put("action", line.getAction() == null ? "add" : line.getAction());
            itemNode.put("quantity", line.getQuantity());
            itemNode.put("state", "approved");

            ObjectNode offeringRef = objectMapper.createObjectNode();
            offeringRef.put("id", line.getProductOfferingId());
            offeringRef.put("name", line.getProductOfferingName() == null
                    ? lookup.offeringName
                    : line.getProductOfferingName());
            offeringRef.put("@type", "ProductOfferingRef");
            offeringRef.put("@referredType", "ProductOffering");
            itemNode.set("productOffering", offeringRef);

            ArrayNode priceArray = objectMapper.createArrayNode();
            priceArray.add(buildOrderPrice("Unit price",
                    lookup.priceType, unit, currency));
            priceArray.add(buildOrderPrice("Line total",
                    lookup.priceType, netLine, currency));
            if (discountAmount.signum() > 0) {
                priceArray.add(buildDiscount(discountAmount, discountPct, currency));
            }
            itemNode.set("itemPrice", priceArray);

            itemNode.put("@type", "QuoteItem");
            items.add(itemNode);

            if ("recurring".equalsIgnoreCase(lookup.priceType)) {
                recurringSubtotal = recurringSubtotal.add(netLine);
            } else {
                oneTimeSubtotal = oneTimeSubtotal.add(netLine);
            }
        }

        BigDecimal taxRecurring = recurringSubtotal
                .multiply(DEFAULT_TAX_RATE)
                .setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal taxOneTime = oneTimeSubtotal
                .multiply(DEFAULT_TAX_RATE)
                .setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal grandTotalRecurring = recurringSubtotal.add(taxRecurring);
        BigDecimal grandTotalOneTime = oneTimeSubtotal.add(taxOneTime);

        ArrayNode totals = objectMapper.createArrayNode();
        if (recurringSubtotal.signum() > 0) {
            totals.add(buildOrderPrice("Recurring subtotal", "recurring", recurringSubtotal, currency));
            totals.add(buildTax("recurring", taxRecurring, currency));
            totals.add(buildOrderPrice("Recurring grand total", "recurring", grandTotalRecurring, currency));
        }
        if (oneTimeSubtotal.signum() > 0) {
            totals.add(buildOrderPrice("One-time subtotal", "oneTime", oneTimeSubtotal, currency));
            totals.add(buildTax("oneTime", taxOneTime, currency));
            totals.add(buildOrderPrice("One-time grand total", "oneTime", grandTotalOneTime, currency));
        }

        Map<String, JsonNode> result = new HashMap<>();
        result.put("quoteItem", items);
        result.put("quoteTotalPrice", totals);
        result.put("taxRate", objectMapper.valueToTree(DEFAULT_TAX_RATE));
        return result;
    }


    private ObjectNode buildOrderPrice(String name, String priceType, BigDecimal value, String currency) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("name", name);
        node.put("priceType", priceType);
        ObjectNode money = objectMapper.createObjectNode();
        money.put("unit", currency);
        money.put("value", value);
        money.put("@type", "Money");
        ObjectNode dutyFreeAmount = objectMapper.createObjectNode();
        dutyFreeAmount.put("unit", currency);
        dutyFreeAmount.put("value", value);
        dutyFreeAmount.put("@type", "Money");
        node.set("price", money);
        node.set("dutyFreeAmount", dutyFreeAmount);
        node.put("@type", "OrderPrice");
        return node;
    }

    private ObjectNode buildTax(String priceType, BigDecimal value, String currency) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("name", "VAT");
        node.put("priceType", priceType);
        ObjectNode money = objectMapper.createObjectNode();
        money.put("unit", currency);
        money.put("value", value);
        money.put("@type", "Money");
        node.set("price", money);
        ObjectNode taxRate = objectMapper.createObjectNode();
        taxRate.put("taxCategory", "VAT");
        taxRate.put("taxRate", DEFAULT_TAX_RATE);
        taxRate.put("@type", "AppliedBillingTaxRate");
        node.set("taxIncluded", taxRate);
        node.put("@type", "OrderPrice");
        return node;
    }

    private ObjectNode buildDiscount(BigDecimal amount, BigDecimal pct, String currency) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("name", "Line discount");
        node.put("priceType", "discount");
        ObjectNode money = objectMapper.createObjectNode();
        money.put("unit", currency);
        money.put("value", amount.negate());
        money.put("@type", "Money");
        node.set("price", money);
        node.put("percentage", pct);
        node.put("@type", "OrderPrice");
        return node;
    }

    /** Look up the unit price for a product offering in the PCM mock corpus. */
    private CatalogLookup lookup(String productOfferingId) {
        JsonNode offerings = mockProvider.loadSuccess("pcm/productOffering", "list");
        JsonNode prices = mockProvider.loadSuccess("pcm/productOfferingPrice", "list");

        String offeringName = productOfferingId;
        String priceRefId = null;
        if (offerings.isArray()) {
            for (JsonNode offering : offerings) {
                if (productOfferingId.equals(textOrNull(offering, "id"))) {
                    offeringName = textOrNull(offering, "name");
                    if (offering.has("productOfferingPrice") && offering.get("productOfferingPrice").isArray()
                            && offering.get("productOfferingPrice").size() > 0) {
                        priceRefId = textOrNull(offering.get("productOfferingPrice").get(0), "id");
                    }
                    break;
                }
            }
        }

        BigDecimal unitPrice = new BigDecimal("99.00"); // sensible default
        String priceType = "recurring";
        if (priceRefId != null && prices.isArray()) {
            for (JsonNode price : prices) {
                if (priceRefId.equals(textOrNull(price, "id"))) {
                    if (price.has("price") && price.get("price").hasNonNull("value")) {
                        unitPrice = price.get("price").get("value").decimalValue();
                    }
                    priceType = textOrNull(price, "priceType");
                    if (priceType == null) priceType = "recurring";
                    break;
                }
            }
        }
        return new CatalogLookup(offeringName, unitPrice, priceType);
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) return null;
        return node.get(field).asText();
    }

    /** Lookup outcome bundle. */
    private record CatalogLookup(String offeringName, BigDecimal unitPrice, String priceType) {}
}
