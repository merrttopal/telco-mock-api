package com.merrt.api.common.dynamic;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Generates randomized but realistic TM Forum-compliant data for all mock domains.
 * Supports multi-language generation based on the Accept-Language header.
 */
@Component
public class TelcoDataFactory {

    private static final DateTimeFormatter ISO_DT = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private String getLang() {
        return LocaleContextHolder.getLocale().getLanguage();
    }

    // ── Localized pools ──────────────────────────────────────────────────────
    private static final Map<String, List<String[]>> CUSTOMERS_POOLS = Map.of(
        "en", List.of(
            new String[]{"cust-1001", "Alicia Fernández", "bill-acct-1001"},
            new String[]{"cust-1077", "James Okafor", "bill-acct-1077"},
            new String[]{"cust-2050", "Demo Enterprise B.V.", "bill-acct-2050"},
            new String[]{"cust-3301", "Yuki Tanaka", "bill-acct-3301"}
        ),
        "tr", List.of(
            new String[]{"cust-9910", "Emre Yıldız", "bill-acct-9910"},
            new String[]{"cust-9911", "Merve Aydın", "bill-acct-9911"},
            new String[]{"cust-9912", "Can Demir", "bill-acct-9912"},
            new String[]{"cust-9913", "Zeynep Kaya", "bill-acct-9913"}
        )
    );

    private static final Map<String, List<String[]>> OFFERINGS_POOLS = Map.of(
        "en", List.of(
            new String[]{"offer-infinity-fiber", "Infinity Fiber 1Gbps", "fiber"},
            new String[]{"offer-pro-mobile-100", "Pro Mobile 100GB", "mobile"},
            new String[]{"offer-5g-unlimited", "5G Unlimited Plan", "mobile"}
        ),
        "tr", List.of(
            new String[]{"offer-infinity-fiber", "Sonsuz Fiber 1Gbps", "fiber"},
            new String[]{"offer-pro-mobile-100", "Mobil Pro 100GB", "mobile"},
            new String[]{"offer-5g-unlimited", "Sınırsız 5G Paketi", "mobile"}
        )
    );

    private static final List<String> STATUSES_ACTIVE = List.of("active", "active", "active", "suspended", "pendingActive");
    private static final List<String> CITIES = List.of("Istanbul", "Ankara", "London", "Berlin", "Amsterdam");
    private static final List<String> COUNTRIES = List.of("TR", "TR", "GB", "DE", "NL");

    private final Random rng = new Random();

    // ── Utility helpers ──────────────────────────────────────────────────────
    private <T> T pick(List<T> list) {
        return list.get(rng.nextInt(list.size()));
    }

    private List<String[]> getCustomerPool() {
        return CUSTOMERS_POOLS.getOrDefault(getLang(), CUSTOMERS_POOLS.get("en"));
    }

    private List<String[]> getOfferingPool() {
        return OFFERINGS_POOLS.getOrDefault(getLang(), OFFERINGS_POOLS.get("en"));
    }

    private String shortId(String prefix) {
        return prefix + "-" + Integer.toHexString(rng.nextInt(0xFFFF)).toUpperCase();
    }

    private String isoNow() { return ISO_DT.format(OffsetDateTime.now()); }
    private String isoDate(int daysOffset) { return ISO_DATE.format(LocalDate.now().plusDays(daysOffset)); }

    private String msisdn() {
        return "+90 5%02d %03d %04d".formatted(rng.nextInt(100), rng.nextInt(1000), rng.nextInt(10000));
    }

    // ── Dynamic Data Generation ──────────────────────────────────────────────

    public Map<String, Object> inventoryProduct() {
        String[] customer = pick(getCustomerPool());
        String[] offering = pick(getOfferingPool());
        String status = pick(STATUSES_ACTIVE);
        String id = "prod-asset-" + shortId("P");
        boolean isMobile = offering[2].equals("mobile");

        List<Map<String, Object>> chars = new ArrayList<>();
        if (isMobile) {
            chars.add(Map.of("name", "msisdn", "value", msisdn(), "valueType", "String", "@type", "Characteristic"));
        }

        Map<String, Object> product = new LinkedHashMap<>();
        product.put("id", id);
        product.put("href", "/tmf-api/productInventory/v4/product/" + id);
        product.put("name", offering[1]);
        product.put("status", status);
        product.put("startDate", isoDate(-(rng.nextInt(365) + 30)) + "T00:00:00Z");
        product.put("productOffering", Map.of("id", offering[0], "name", offering[1]));
        product.put("relatedParty", List.of(Map.of("id", customer[0], "name", customer[1], "role", "Customer")));
        product.put("productCharacteristic", chars);
        product.put("@type", "Product");
        return product;
    }

    public List<Map<String, Object>> inventoryList(int count) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < count; i++) result.add(inventoryProduct());
        return result;
    }

    public Map<String, Object> customer() {
        String[] c = pick(getCustomerPool());
        String id = "cust-" + shortId("C");
        
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("href", "/tmf-api/customerManagement/v4/customer/" + id);
        m.put("name", c[1]);
        m.put("status", "active");
        m.put("characteristic", List.of(
            Map.of("name", "preferredLanguage", "value", getLang())
        ));
        m.put("@type", "Customer");
        return m;
    }

    public List<Map<String, Object>> customerList(int count) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < count; i++) result.add(customer());
        return result;
    }

    public Map<String, Object> payment() {
        String id = "payment-" + shortId("PAY");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("status", "success");
        m.put("amount", Map.of("unit", "EUR", "value", 29.99));
        m.put("paymentDate", isoNow());
        m.put("@type", "Payment");
        return m;
    }

    public List<Map<String, Object>> paymentList(int count) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < count; i++) result.add(payment());
        return result;
    }

    public Map<String, Object> productOffering() {
        String[] offering = pick(getOfferingPool());
        String id = "po-" + shortId("PO");

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", offering[1]);
        m.put("description", getLang().equals("tr") ? offering[1] + " için TMF uyumlu teklif" : "TMF-compliant offering for " + offering[1]);
        m.put("lifecycleStatus", "Active");
        m.put("@type", "ProductOffering");
        return m;
    }

    public List<Map<String, Object>> productOfferingList(int count) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < count; i++) result.add(productOffering());
        return result;
    }

    public Map<String, Object> quote() {
        String[] offering = pick(getOfferingPool());
        String id = "quote-" + shortId("Q");

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("description", getLang().equals("tr") ? offering[1] + " teklifi" : "Quote for " + offering[1]);
        m.put("state", "InProgress");
        m.put("quoteDate", isoNow());
        m.put("quoteItem", List.of(Map.of(
            "id", "1",
            "productOffering", Map.of("id", offering[0], "name", offering[1])
        )));
        m.put("@type", "Quote");
        return m;
    }

    public List<Map<String, Object>> quoteList(int count) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < count; i++) result.add(quote());
        return result;
    }

    public int randomCount(int min, int max) {
        return min + rng.nextInt(max - min + 1);
    }
}
