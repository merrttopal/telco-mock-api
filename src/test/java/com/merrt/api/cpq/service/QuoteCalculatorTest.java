package com.merrt.api.cpq.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.merrt.api.common.mock.JsonMockProvider;
import com.merrt.api.config.MerrtMockProperties;
import com.merrt.api.cpq.dto.QuoteItemRequest;
import com.merrt.api.cpq.dto.QuoteRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tests the deterministic computation of line totals, discounts, taxes and
 * grand totals.
 *
 * <p>Uses the real {@link JsonMockProvider} pointed at {@code mocks/} so the
 * calculator's lookup against PCM offerings/prices is exercised end-to-end.</p>
 */
class QuoteCalculatorTest {

    private QuoteCalculator calculator;
    private ObjectMapper mapper;

    @BeforeEach
    void setup() {
        mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        MerrtMockProperties props = new MerrtMockProperties(
                new MerrtMockProperties.Api("api.merrt.com.tr", "merrt", "", "x@y", "z", "1"),
                new MerrtMockProperties.Mock("mocks", true, 0, "X-Mock-Scenario", "X-Request-Id"),
                null);
        JsonMockProvider provider = new JsonMockProvider(mapper, props);
        calculator = new QuoteCalculator(provider, mapper);
    }

    private QuoteRequest single(String offeringId, int quantity) {
        return single(offeringId, quantity, null, null);
    }

    private QuoteRequest single(String offeringId, int quantity, BigDecimal discountPct, BigDecimal override) {
        QuoteItemRequest item = QuoteItemRequest.builder()
                .productOfferingId(offeringId)
                .quantity(quantity)
                .discountPercentage(discountPct)
                .overrideUnitPrice(override)
                .build();
        return QuoteRequest.builder()
                .customerId("cust-test")
                .customerName("Test Buyer")
                .currency("TRY")
                .quoteItem(List.of(item))
                .build();
    }

    private BigDecimal money(JsonNode node) {
        return node.get("price").get("value").decimalValue();
    }

    private BigDecimal firstTotalByName(ArrayNode totals, String name) {
        for (JsonNode n : totals) {
            if (name.equals(n.get("name").asText())) {
                return money(n);
            }
        }
        throw new AssertionError("Total named '" + name + "' not found in " + totals);
    }

    // -------------------- Single recurring item --------------------

    @Test
    @DisplayName("1x Infinity Fiber (899.90/mo) → subtotal 899.90, VAT 179.98, grand 1079.88")
    void singleRecurringItem() {
        QuoteRequest request = single("offer-infinity-fiber", 1);
        Map<String, JsonNode> result = calculator.compute(request);

        ArrayNode items = (ArrayNode) result.get("quoteItem");
        ArrayNode totals = (ArrayNode) result.get("quoteTotalPrice");

        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("productOffering").get("name").asText()).isEqualTo("Infinity Fiber Bundle");
        assertThat(items.get(0).get("quantity").asInt()).isEqualTo(1);
        assertThat(items.get(0).get("itemPrice").get(0).get("name").asText()).isEqualTo("Unit price");
        assertThat(items.get(0).get("itemPrice").get(0).get("price").get("value").decimalValue())
                .isEqualByComparingTo("899.90");

        assertThat(firstTotalByName(totals, "Recurring subtotal")).isEqualByComparingTo("899.90");
        assertThat(firstTotalByName(totals, "VAT")).isEqualByComparingTo("179.98");
        assertThat(firstTotalByName(totals, "Recurring grand total")).isEqualByComparingTo("1079.88");
    }

    // -------------------- Multiple recurring items --------------------

    @Test
    @DisplayName("1x Infinity Fiber + 2x Pro Mobile → grand total 2399.64")
    void mixedRecurringItems() {
        QuoteItemRequest fiber = QuoteItemRequest.builder()
                .productOfferingId("offer-infinity-fiber").quantity(1).build();
        QuoteItemRequest pro = QuoteItemRequest.builder()
                .productOfferingId("offer-pro-mobile").quantity(2).build();
        QuoteRequest request = QuoteRequest.builder()
                .customerId("cust-1").currency("TRY")
                .quoteItem(List.of(fiber, pro)).build();

        Map<String, JsonNode> result = calculator.compute(request);
        ArrayNode totals = (ArrayNode) result.get("quoteTotalPrice");

        // 899.90 + 2 * 549.90 = 1999.70
        assertThat(firstTotalByName(totals, "Recurring subtotal")).isEqualByComparingTo("1999.70");
        // 1999.70 * 0.20 = 399.94
        assertThat(firstTotalByName(totals, "VAT")).isEqualByComparingTo("399.94");
        // 1999.70 + 399.94 = 2399.64
        assertThat(firstTotalByName(totals, "Recurring grand total")).isEqualByComparingTo("2399.64");
    }

    // -------------------- Discounts --------------------

    @Test
    @DisplayName("3x Pro Mobile with 15% line discount → grand total 1682.69")
    void lineDiscount() {
        QuoteRequest request = single("offer-pro-mobile", 3, new BigDecimal("15"), null);
        Map<String, JsonNode> result = calculator.compute(request);
        ArrayNode totals = (ArrayNode) result.get("quoteTotalPrice");
        ArrayNode items = (ArrayNode) result.get("quoteItem");

        // Line: 3 * 549.90 = 1649.70 ; discount 15% = 247.455 → 247.46 ; net 1402.24
        assertThat(items.get(0).get("itemPrice").get(1).get("price").get("value").decimalValue())
                .isEqualByComparingTo("1402.24");

        // Discount entry should be present as the third entry with negative value
        boolean hasDiscount = false;
        for (JsonNode price : items.get(0).get("itemPrice")) {
            if ("Line discount".equals(price.get("name").asText())) {
                assertThat(price.get("price").get("value").decimalValue()).isNegative();
                hasDiscount = true;
            }
        }
        assertThat(hasDiscount).isTrue();

        // VAT 20% of 1402.24 = 280.448 → 280.45
        assertThat(firstTotalByName(totals, "VAT")).isEqualByComparingTo("280.45");
        assertThat(firstTotalByName(totals, "Recurring grand total")).isEqualByComparingTo("1682.69");
    }

    // -------------------- Override unit price --------------------

    @Test
    @DisplayName("overrideUnitPrice wins over catalog lookup")
    void overrideUnitPrice() {
        QuoteRequest request = single("offer-pro-mobile", 1, null, new BigDecimal("100.00"));
        Map<String, JsonNode> result = calculator.compute(request);
        ArrayNode items = (ArrayNode) result.get("quoteItem");

        assertThat(items.get(0).get("itemPrice").get(0).get("price").get("value").decimalValue())
                .isEqualByComparingTo("100.00");
    }

    // -------------------- One-time pricing --------------------

    @Test
    @DisplayName("One-time price (Flex Prepaid) yields a One-time grand total, no Recurring totals")
    void oneTimePricing() {
        QuoteRequest request = single("offer-flex-prepaid", 2);
        Map<String, JsonNode> result = calculator.compute(request);
        ArrayNode totals = (ArrayNode) result.get("quoteTotalPrice");

        // Flex Prepaid = 149.00 one-time, 2 * 149 = 298.00
        assertThat(firstTotalByName(totals, "One-time subtotal")).isEqualByComparingTo("298.00");
        assertThat(firstTotalByName(totals, "VAT")).isEqualByComparingTo("59.60");
        assertThat(firstTotalByName(totals, "One-time grand total")).isEqualByComparingTo("357.60");

        // No "Recurring subtotal" entry should be present
        for (JsonNode total : totals) {
            assertThat(total.get("name").asText()).doesNotStartWith("Recurring");
        }
    }

    // -------------------- Mixed recurring + one-time --------------------

    @Test
    @DisplayName("Mixed recurring + one-time produces two separate grand totals")
    void mixedRecurringAndOneTime() {
        QuoteItemRequest fiber = QuoteItemRequest.builder()
                .productOfferingId("offer-infinity-fiber").quantity(1).build();
        QuoteItemRequest prepaid = QuoteItemRequest.builder()
                .productOfferingId("offer-flex-prepaid").quantity(1).build();
        QuoteRequest request = QuoteRequest.builder()
                .customerId("cust-mix").currency("TRY")
                .quoteItem(List.of(fiber, prepaid)).build();

        Map<String, JsonNode> result = calculator.compute(request);
        ArrayNode totals = (ArrayNode) result.get("quoteTotalPrice");

        assertThat(firstTotalByName(totals, "Recurring subtotal")).isEqualByComparingTo("899.90");
        assertThat(firstTotalByName(totals, "Recurring grand total")).isEqualByComparingTo("1079.88");
        assertThat(firstTotalByName(totals, "One-time subtotal")).isEqualByComparingTo("149.00");
        assertThat(firstTotalByName(totals, "One-time grand total")).isEqualByComparingTo("178.80");
    }

    // -------------------- Unknown offering --------------------

    @Test
    @DisplayName("Unknown offering falls back to default unit price (99.00)")
    void unknownOfferingDefault() {
        QuoteRequest request = single("offer-nonsense", 5);
        Map<String, JsonNode> result = calculator.compute(request);
        ArrayNode items = (ArrayNode) result.get("quoteItem");

        // Default unit price is 99.00
        assertThat(items.get(0).get("itemPrice").get(0).get("price").get("value").decimalValue())
                .isEqualByComparingTo("99.00");
    }

    @Test
    @DisplayName("VAT rate exposed in result map equals 20%")
    void taxRateExposed() {
        QuoteRequest request = single("offer-infinity-fiber", 1);
        Map<String, JsonNode> result = calculator.compute(request);
        assertThat(result.get("taxRate").decimalValue()).isEqualByComparingTo("0.20");
    }

    @Test
    @DisplayName("Rounding uses HALF_UP at scale 2")
    void rounding() {
        // 3 * 549.90 * 0.15 = 247.455 should round to 247.46 (HALF_UP)
        QuoteRequest request = single("offer-pro-mobile", 3, new BigDecimal("15"), null);
        Map<String, JsonNode> result = calculator.compute(request);
        ArrayNode items = (ArrayNode) result.get("quoteItem");
        // Discount line price is negated
        for (JsonNode price : items.get(0).get("itemPrice")) {
            if ("Line discount".equals(price.get("name").asText())) {
                assertThat(price.get("price").get("value").decimalValue().abs())
                        .isEqualByComparingTo("247.46");
            }
        }
    }
}
