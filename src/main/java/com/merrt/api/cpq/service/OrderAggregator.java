package com.merrt.api.cpq.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.mock.JsonMockProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

/**
 * Heavy-lifting helper that turns flat request data into the deeply-nested
 * TMF622 ProductOrder structure expected by enterprise consumers.
 *
 * <p>Responsibilities:</p>
 * <ul>
 *   <li>Expand a quote-item into a full {@code productOrderItem} including
 *       {@code product.productCharacteristic[]} populated from the PCM
 *       specification corpus.</li>
 *   <li>Compute layered pricing: duty-free amount, VAT and SCT tax items,
 *       optional welcome promotion {@code priceAlteration}, recurring and
 *       one-time grand totals.</li>
 *   <li>Generate the {@code fulfillmentExecutionDetail.executionMilestone[]}
 *       array with realistic scheduled and actual dates.</li>
 *   <li>Synthesise notes, attachments and external system references that
 *       make the response look like it came from a production BSS.</li>
 * </ul>
 */
@Component
public class OrderAggregator {

    public static final BigDecimal VAT_RATE = new BigDecimal("0.20");
    public static final BigDecimal SCT_RATE = new BigDecimal("0.10");

    private static final int MONEY_SCALE = 2;
    private static final String BASE_HREF = "/tmf-api/productOrderingManagement/v4/productOrder/";

    private final JsonMockProvider mockProvider;
    private final ObjectMapper objectMapper;

    public OrderAggregator(JsonMockProvider mockProvider, ObjectMapper objectMapper) {
        this.mockProvider = mockProvider;
        this.objectMapper = objectMapper;
    }

    public ObjectNode buildProductOrderItem(JsonNode incoming, int sequence, String currency, String billingAccountId) {
        String offeringId = textOr(incoming, "productOfferingId", "offer-unknown");
        int quantity = incoming.path("quantity").asInt(1);
        String action = textOr(incoming, "action", "add");
        BigDecimal discountPct = decimalOr(incoming, "discountPercentage", BigDecimal.ZERO);
        BigDecimal override = incoming.has("overrideUnitPrice") && !incoming.get("overrideUnitPrice").isNull()
                ? incoming.get("overrideUnitPrice").decimalValue()
                : null;

        CatalogLookup lookup = lookup(offeringId);
        BigDecimal unit = override != null ? override : lookup.unitPrice();
        BigDecimal lineGross = unit.multiply(BigDecimal.valueOf(quantity));
        BigDecimal lineDiscount = lineGross.multiply(discountPct)
                .divide(BigDecimal.valueOf(100), MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal dutyFree = lineGross.subtract(lineDiscount).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        boolean isMobile = isMobileOffering(lookup);
        BigDecimal vat = dutyFree.multiply(VAT_RATE).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal sct = isMobile
                ? dutyFree.multiply(SCT_RATE).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal taxIncluded = dutyFree.add(vat).add(sct).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        ObjectNode item = objectMapper.createObjectNode();
        item.put("id", String.valueOf(sequence));
        item.put("action", action);
        item.put("state", "acknowledged");
        item.put("quantity", quantity);

        ObjectNode product = item.putObject("product");
        product.put("isBundle", lookup.bundle());
        product.put("name", lookup.offeringName());
        product.put("@type", "Product");
        ArrayNode productCharacteristic = product.putArray("productCharacteristic");
        for (JsonNode characteristic : lookup.characteristics()) {
            productCharacteristic.add(characteristic.deepCopy());
        }
        product.putArray("place");
        product.putArray("relatedParty");

        ObjectNode offeringRef = item.putObject("productOffering");
        offeringRef.put("id", offeringId);
        offeringRef.put("name", lookup.offeringName());
        offeringRef.put("@type", "ProductOfferingRef");
        offeringRef.put("@referredType", "ProductOffering");

        ArrayNode itemPrices = item.putArray("itemPrice");
        itemPrices.add(buildItemPrice(lookup.priceType(), unit, dutyFree, vat, sct, taxIncluded,
                currency, billingAccountId, isMobile, quantity));

        if (discountPct.signum() > 0) {
            ObjectNode firstPrice = (ObjectNode) itemPrices.get(0);
            ArrayNode alterations = firstPrice.has("priceAlteration") && firstPrice.get("priceAlteration").isArray()
                    ? (ArrayNode) firstPrice.get("priceAlteration")
                    : firstPrice.putArray("priceAlteration");
            ObjectNode alteration = alterations.addObject();
            BigDecimal normalizedPct = discountPct.stripTrailingZeros();
            if (normalizedPct.scale() < 0) {
                normalizedPct = normalizedPct.setScale(0, RoundingMode.UNNECESSARY);
            }
            alteration.put("name", "Customer-applied discount");
            alteration.put("description", "Line-level discount of " + normalizedPct.toPlainString() + "%");
            alteration.put("priceType", lookup.priceType());
            alteration.put("priority", 1);
            alteration.put("applicationDuration", 0);
            alteration.put("@type", "PriceAlteration");
            ObjectNode price = alteration.putObject("price");
            price.put("percentage", normalizedPct.negate());
            price.put("@type", "Price");
            ObjectNode amount = price.putObject("dutyFreeAmount");
            amount.put("unit", currency);
            amount.put("value", lineDiscount.negate());
            amount.put("@type", "Money");
        }

        ArrayNode itemTotalPrice = item.putArray("itemTotalPrice");
        ObjectNode totalEntry = itemTotalPrice.addObject();
        totalEntry.put("name", "Line total (tax included)");
        totalEntry.put("priceType", lookup.priceType());
        ObjectNode totalMoney = totalEntry.putObject("price");
        ObjectNode totalDutyFree = totalMoney.putObject("dutyFreeAmount");
        totalDutyFree.put("unit", currency);
        totalDutyFree.put("value", dutyFree);
        totalDutyFree.put("@type", "Money");
        ObjectNode totalTaxIncluded = totalMoney.putObject("taxIncludedAmount");
        totalTaxIncluded.put("unit", currency);
        totalTaxIncluded.put("value", taxIncluded);
        totalTaxIncluded.put("@type", "Money");
        totalEntry.put("@type", "OrderPrice");

        if (billingAccountId != null) {
            ObjectNode itemBilling = item.putObject("billingAccount");
            itemBilling.put("id", billingAccountId);
            itemBilling.put("href", "/tmf-api/accountManagement/v4/billingAccount/" + billingAccountId);
            itemBilling.put("@type", "BillingAccountRef");
            itemBilling.put("@referredType", "BillingAccount");
        }

        item.put("@type", "ProductOrderItem");
        return item;
    }

    private ObjectNode buildItemPrice(String priceType, BigDecimal unit, BigDecimal dutyFree,
                                     BigDecimal vat, BigDecimal sct, BigDecimal taxIncluded,
                                     String currency, String billingAccountId, boolean isMobile,
                                     int quantity) {
        ObjectNode entry = objectMapper.createObjectNode();
        entry.put("name", priceType.equals("recurring")
                ? "Monthly recurring charge"
                : "One-time charge");
        entry.put("description", "Unit price × quantity " + quantity + " (taxes itemised separately)");
        entry.put("priceType", priceType);
        if ("recurring".equals(priceType)) {
            entry.put("recurringChargePeriodType", "month");
            entry.put("recurringChargePeriodLength", 1);
        }

        ObjectNode price = entry.putObject("price");
        ObjectNode dutyFreeMoney = price.putObject("dutyFreeAmount");
        dutyFreeMoney.put("unit", currency);
        dutyFreeMoney.put("value", dutyFree);
        dutyFreeMoney.put("@type", "Money");
        ObjectNode unitMoney = price.putObject("unitPrice");
        unitMoney.put("unit", currency);
        unitMoney.put("value", unit);
        unitMoney.put("@type", "Money");
        ObjectNode taxIncMoney = price.putObject("taxIncludedAmount");
        taxIncMoney.put("unit", currency);
        taxIncMoney.put("value", taxIncluded);
        taxIncMoney.put("@type", "Money");
        price.put("@type", "Price");

        ArrayNode taxItems = entry.putArray("taxItem");
        taxItems.add(buildTaxItem("VAT", "Value Added Tax", VAT_RATE, vat, currency));
        if (isMobile && sct.signum() > 0) {
            taxItems.add(buildTaxItem("SCT", "Special Communication Tax", SCT_RATE, sct, currency));
        }

        entry.putArray("priceAlteration");
        if (billingAccountId != null) {
            ObjectNode billing = entry.putObject("billingAccount");
            billing.put("id", billingAccountId);
            billing.put("@type", "BillingAccountRef");
            billing.put("@referredType", "BillingAccount");
        }
        entry.put("@type", "OrderPrice");
        return entry;
    }

    private ObjectNode buildTaxItem(String category, String description, BigDecimal rate,
                                    BigDecimal amount, String currency) {
        ObjectNode tax = objectMapper.createObjectNode();
        tax.put("taxCategory", category);
        tax.put("taxRate", rate);
        tax.put("description", description);
        ObjectNode taxAmount = tax.putObject("taxAmount");
        taxAmount.put("unit", currency);
        taxAmount.put("value", amount);
        taxAmount.put("@type", "Money");
        tax.put("@type", "TaxItem");
        return tax;
    }

    public ArrayNode aggregateOrderTotals(ArrayNode orderItems, String currency) {
        BigDecimal recurringDutyFree = BigDecimal.ZERO;
        BigDecimal recurringVat = BigDecimal.ZERO;
        BigDecimal recurringSct = BigDecimal.ZERO;
        BigDecimal oneTimeDutyFree = BigDecimal.ZERO;
        BigDecimal oneTimeVat = BigDecimal.ZERO;
        BigDecimal oneTimeSct = BigDecimal.ZERO;

        for (JsonNode item : orderItems) {
            for (JsonNode price : item.path("itemPrice")) {
                BigDecimal dutyFree = decimalOr(price.path("price").path("dutyFreeAmount"), "value", BigDecimal.ZERO);
                BigDecimal vat = sumTax(price, "VAT");
                BigDecimal sct = sumTax(price, "SCT");
                if ("recurring".equals(price.path("priceType").asText())) {
                    recurringDutyFree = recurringDutyFree.add(dutyFree);
                    recurringVat = recurringVat.add(vat);
                    recurringSct = recurringSct.add(sct);
                } else {
                    oneTimeDutyFree = oneTimeDutyFree.add(dutyFree);
                    oneTimeVat = oneTimeVat.add(vat);
                    oneTimeSct = oneTimeSct.add(sct);
                }
            }
        }

        ArrayNode totals = objectMapper.createArrayNode();
        if (recurringDutyFree.signum() > 0) {
            totals.add(buildAggregate("Recurring duty-free total", "recurring", recurringDutyFree, currency));
            totals.add(buildAggregate("Recurring VAT", "recurring", recurringVat, currency));
            if (recurringSct.signum() > 0) {
                totals.add(buildAggregate("Recurring SCT", "recurring", recurringSct, currency));
            }
            totals.add(buildAggregate("Recurring tax-included total", "recurring",
                    recurringDutyFree.add(recurringVat).add(recurringSct), currency));
        }
        if (oneTimeDutyFree.signum() > 0) {
            totals.add(buildAggregate("One-time duty-free total", "oneTime", oneTimeDutyFree, currency));
            totals.add(buildAggregate("One-time VAT", "oneTime", oneTimeVat, currency));
            if (oneTimeSct.signum() > 0) {
                totals.add(buildAggregate("One-time SCT", "oneTime", oneTimeSct, currency));
            }
            totals.add(buildAggregate("One-time tax-included total", "oneTime",
                    oneTimeDutyFree.add(oneTimeVat).add(oneTimeSct), currency));
        }
        return totals;
    }

    private ObjectNode buildAggregate(String name, String priceType, BigDecimal amount, String currency) {
        ObjectNode entry = objectMapper.createObjectNode();
        entry.put("name", name);
        entry.put("priceType", priceType);
        ObjectNode price = entry.putObject("price");
        price.put("unit", currency);
        price.put("value", amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP));
        price.put("@type", "Money");
        entry.put("@type", "OrderPrice");
        return entry;
    }

    private BigDecimal sumTax(JsonNode itemPrice, String category) {
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode tax : itemPrice.path("taxItem")) {
            if (category.equalsIgnoreCase(tax.path("taxCategory").asText())) {
                total = total.add(decimalOr(tax.path("taxAmount"), "value", BigDecimal.ZERO));
            }
        }
        return total;
    }

    public ObjectNode buildFulfillmentExecutionDetail(boolean submitted) {
        OffsetDateTime start = OffsetDateTime.now();
        ObjectNode root = objectMapper.createObjectNode();
        root.put("fulfillmentStrategy", "standard");
        root.put("executionStartDate", start.toString());
        root.put("estimatedCompletionDate", start.plusDays(7).toString());
        root.put("@type", "FulfillmentExecutionDetail");

        ArrayNode milestones = root.putArray("executionMilestone");
        milestones.add(milestone("fm-validation", "Order Validation",
                submitted ? "completed" : "pending", start, submitted ? start : null));
        milestones.add(milestone("fm-credit-check", "Credit Verification",
                submitted ? "completed" : "pending",
                start.plusMinutes(2), submitted ? start.plusMinutes(2) : null));
        milestones.add(milestone("fm-resource-reservation", "Resource Reservation (MSISDN / port allocation)",
                submitted ? "in_progress" : "pending",
                start.plusMinutes(15), null));
        milestones.add(milestone("fm-billing-setup", "Billing Account Configuration",
                "pending", start.plusHours(1), null));
        milestones.add(milestone("fm-activation", "Service Activation",
                "pending", start.plusDays(2), null));
        milestones.add(milestone("fm-shipment", "Hardware Shipment",
                "pending", start.plusDays(3), null));
        milestones.add(milestone("fm-installation", "Field Installation",
                "pending", start.plusDays(6), null));
        milestones.add(milestone("fm-welcome", "Welcome Notification",
                "pending", start.plusDays(7), null));
        return root;
    }

    private ObjectNode milestone(String id, String name, String status, OffsetDateTime scheduled, OffsetDateTime actual) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("id", id);
        node.put("name", name);
        node.put("milestoneStatus", status);
        node.put("scheduledDate", scheduled.toString());
        if (actual != null) {
            node.put("actualDate", actual.toString());
        }
        node.put("@type", "ExecutionMilestone");
        return node;
    }

    public ArrayNode buildSystemNotes(String orderId, String submittedBy, boolean submitted) {
        ArrayNode notes = objectMapper.createArrayNode();
        notes.add(note(orderId + "-note-1", "system",
                "Order " + orderId + " accepted via API"));
        if (submitted) {
            notes.add(note(orderId + "-note-2", "system",
                    "Credit verification completed. Credit score band: A (720+)."));
            notes.add(note(orderId + "-note-3", "system",
                    "Submitted by client '" + submittedBy + "' for downstream fulfilment."));
            notes.add(note(orderId + "-note-4", "operations",
                    "Awaiting MSISDN allocation from RIM."));
        }
        return notes;
    }

    private ObjectNode note(String id, String author, String text) {
        ObjectNode note = objectMapper.createObjectNode();
        note.put("id", id);
        note.put("author", author);
        note.put("date", OffsetDateTime.now().toString());
        note.put("text", text);
        note.put("@type", "Note");
        return note;
    }

    public ArrayNode buildAttachments(String orderId) {
        ArrayNode attachments = objectMapper.createArrayNode();
        String base = "https://api.merrt.com.tr/attachments/" + orderId;
        attachments.add(attachment(orderId + "-att-1", "OrderConfirmation.pdf",
                "Order confirmation receipt", "application/pdf", 234567, base + "/confirmation.pdf"));
        attachments.add(attachment(orderId + "-att-2", "TermsAndConditions.pdf",
                "Customer terms and conditions, version 3.2",
                "application/pdf", 187234, base + "/terms.pdf"));
        attachments.add(attachment(orderId + "-att-3", "InstallationSchedule.ics",
                "Field engineer appointment ICS calendar",
                "text/calendar", 3120, base + "/install.ics"));
        attachments.add(attachment(orderId + "-att-4", "WelcomeKit.pdf",
                "Welcome pack with service guide",
                "application/pdf", 412900, base + "/welcome.pdf"));
        return attachments;
    }

    private ObjectNode attachment(String id, String name, String description, String mime, long size, String url) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("id", id);
        node.put("name", name);
        node.put("description", description);
        node.put("mimeType", mime);
        node.put("size", size);
        node.put("url", url);
        node.put("@type", "Attachment");
        return node;
    }

    public ArrayNode buildExternalIds(String orderId) {
        ArrayNode externalIds = objectMapper.createArrayNode();
        externalIds.add(externalId("CRM-" + orderId.toUpperCase(Locale.ROOT), "CRM", "Reference"));
        externalIds.add(externalId("ERP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT),
                "ERP", "InvoiceLink"));
        externalIds.add(externalId("BSCS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT),
                "Billing", "BillingReference"));
        externalIds.add(externalId("FIN-" + System.currentTimeMillis(),
                "Finance", "LedgerReference"));
        return externalIds;
    }

    private ObjectNode externalId(String id, String owner, String type) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("id", id);
        node.put("owner", owner);
        node.put("type", type);
        node.put("@type", "ExternalIdentifier");
        return node;
    }

    private CatalogLookup lookup(String productOfferingId) {
        JsonNode offerings = mockProvider.loadSuccess("pcm/productOffering", "list");
        JsonNode prices = mockProvider.loadSuccess("pcm/productOfferingPrice", "list");
        JsonNode specs = mockProvider.loadSuccess("pcm/productSpecification", "list");

        String offeringName = productOfferingId;
        String specRefId = null;
        String priceRefId = null;
        java.util.List<String> categoryIds = new java.util.ArrayList<>();
        boolean bundle = false;

        if (offerings.isArray()) {
            for (JsonNode offering : offerings) {
                if (productOfferingId.equals(offering.path("id").asText())) {
                    offeringName = offering.path("name").asText(offeringName);
                    bundle = offering.path("isBundle").asBoolean(false);
                    if (offering.path("productSpecification").isObject()) {
                        specRefId = offering.path("productSpecification").path("id").asText(null);
                    }
                    if (offering.path("productOfferingPrice").isArray() && offering.path("productOfferingPrice").size() > 0) {
                        priceRefId = offering.path("productOfferingPrice").get(0).path("id").asText(null);
                    }
                    for (JsonNode category : offering.path("category")) {
                        if (category.has("id")) {
                            categoryIds.add(category.get("id").asText());
                        }
                    }
                    break;
                }
            }
        }

        BigDecimal unitPrice = new BigDecimal("99.00");
        String priceType = "recurring";
        if (priceRefId != null && prices.isArray()) {
            for (JsonNode price : prices) {
                if (priceRefId.equals(price.path("id").asText())) {
                    if (price.path("price").path("value").isNumber()) {
                        unitPrice = price.path("price").path("value").decimalValue();
                    }
                    priceType = price.path("priceType").asText("recurring");
                    break;
                }
            }
        }

        ArrayNode characteristics = objectMapper.createArrayNode();
        if (specRefId != null && specs.isArray()) {
            for (JsonNode spec : specs) {
                if (specRefId.equals(spec.path("id").asText())) {
                    for (JsonNode specChar : spec.path("productSpecCharacteristic")) {
                        ObjectNode characteristic = objectMapper.createObjectNode();
                        characteristic.put("name", specChar.path("name").asText());
                        characteristic.put("valueType", specChar.path("valueType").asText("String"));
                        JsonNode values = specChar.path("productSpecCharacteristicValue");
                        if (values.isArray() && values.size() > 0) {
                            JsonNode defaultValue = values.get(0);
                            for (JsonNode candidate : values) {
                                if (candidate.path("isDefault").asBoolean(false)) {
                                    defaultValue = candidate;
                                    break;
                                }
                            }
                            characteristic.set("value", defaultValue.path("value").deepCopy());
                            if (defaultValue.has("unitOfMeasure")) {
                                characteristic.put("unitOfMeasure",
                                        defaultValue.path("unitOfMeasure").asText());
                            }
                        }
                        characteristic.put("@type", "Characteristic");
                        characteristics.add(characteristic);
                    }
                    break;
                }
            }
        }

        return new CatalogLookup(offeringName, unitPrice, priceType, bundle, characteristics, categoryIds);
    }

    private boolean isMobileOffering(CatalogLookup lookup) {
        String lowerName = lookup.offeringName().toLowerCase(Locale.ROOT);
        if (lowerName.contains("mobile") || lowerName.contains("roaming")) return true;
        for (String categoryId : lookup.categories()) {
            String lowerCat = categoryId.toLowerCase(Locale.ROOT);
            if (lowerCat.contains("prepaid") || lowerCat.contains("postpaid") || lowerCat.contains("mobile")) {
                return true;
            }
        }
        return false;
    }

    public String resolveHref(String orderId) {
        return BASE_HREF + orderId;
    }

    private String textOr(JsonNode node, String field, String fallback) {
        return node.hasNonNull(field) ? node.get(field).asText() : fallback;
    }

    private BigDecimal decimalOr(JsonNode node, String field, BigDecimal fallback) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return fallback;
        JsonNode value = node.get(field);
        return value.isNumber() ? value.decimalValue() : new BigDecimal(value.asText("0"));
    }

    private record CatalogLookup(String offeringName, BigDecimal unitPrice, String priceType,
                                  boolean bundle, ArrayNode characteristics, java.util.List<String> categories) {}
}
