package com.merrt.api.cpq.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.cpq.dto.ProductOrderRequest;
import com.merrt.api.cpq.service.CpqService;
import com.merrt.api.cpq.service.ProductOrderLifecycleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Map;

/**
 * TMF622 Product Ordering — full stateful lifecycle.
 *
 * <p>The order progresses through three deepening shapes:
 * <ol>
 *   <li><b>Initialize</b> (POST) — generates ids, related parties, billing
 *       reference, items computed with VAT + SCT breakdowns.</li>
 *   <li><b>Enrich</b> (PATCH) — merges relatedParty, place, productOrderItem,
 *       notes, attachments. Pricing is recomputed when items change.</li>
 *   <li><b>Submit</b> (POST submit) — finalises the order, adds the full
 *       fulfillment execution detail, system notes and attachment pack.</li>
 * </ol>
 *
 * <p>An in-memory order store retains state for one hour so the same id can
 * be observed evolving across calls.</p>
 */
@RestController
@RequestMapping(
        path = "/tmf-api/productOrderingManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = { MediaType.APPLICATION_JSON_VALUE, MediaType.ALL_VALUE }
)
@Tag(name = "TMF622 Product Order", description = "Stateful product order lifecycle: create → enrich → submit")
public class ProductOrderController {

    private final CpqService cpqService;
    private final ProductOrderLifecycleService lifecycleService;

    public ProductOrderController(CpqService cpqService,
                                  ProductOrderLifecycleService lifecycleService) {
        this.cpqService = cpqService;
        this.lifecycleService = lifecycleService;
    }

    @PostMapping("/productOrder")
    @Operation(
            summary = "Initialize a product order",
            description = """
                    Open a TMF622 product order at the start of an order-capture flow.
                    The response carries a fresh id, three relatedParty entries
                    (Customer, Payer, User), a billing-account reference, an externalId
                    pack, system notes and a placeholder fulfilment plan.
                    
                    The order is parked in the in-memory lifecycle store for one hour so
                    it can be enriched (PATCH) and submitted (POST submit) via the
                    follow-up endpoints. **Copy the `id` from the response** to use it
                    on subsequent calls.
                    
                    Pricing per line is computed with VAT (20%) plus SCT (10%) on mobile
                    / telecom items.
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ProductOrderRequest.class),
                            examples = {
                                    @ExampleObject(name = "Fibre — single line",
                                            summary = "1 × Infinity Fiber Bundle for Demo Customer One",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "quoteId": "quote-001",
                                                      "channel": "channel-online",
                                                      "billingAccountId": "bill-acct-1001",
                                                      "category": "consumer",
                                                      "priority": "2",
                                                      "productOrderItem": [
                                                        { "productOfferingId": "offer-infinity-fiber", "quantity": 1, "action": "add" }
                                                      ]
                                                    }"""),
                                    @ExampleObject(name = "Fibre + 2 × Mobile (10% discount on mobile)",
                                            summary = "Mixed order with priceAlteration",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "billingAccountId": "bill-acct-1001",
                                                      "channel": "channel-online",
                                                      "category": "consumer",
                                                      "description": "Family bundle",
                                                      "productOrderItem": [
                                                        { "productOfferingId": "offer-infinity-fiber", "quantity": 1 },
                                                        { "productOfferingId": "offer-pro-mobile",     "quantity": 2, "discountPercentage": 10 }
                                                      ]
                                                    }"""),
                                    @ExampleObject(name = "Enterprise (B2B channel)",
                                            summary = "Enterprise Data Pool 500GB for Demo Enterprise B.V.",
                                            value = """
                                                    {
                                                      "customerId": "cust-2050",
                                                      "customerName": "Demo Enterprise B.V.",
                                                      "channel": "channel-b2b",
                                                      "billingAccountId": "bill-acct-2050",
                                                      "category": "enterprise",
                                                      "priority": "1",
                                                      "description": "Q3 corporate fleet expansion",
                                                      "productOrderItem": [
                                                        { "productOfferingId": "offer-enterprise-pool", "quantity": 1 }
                                                      ]
                                                    }""")
                            }))
    )
    public ResponseEntity<JsonNode> initialize(@Valid @RequestBody ProductOrderRequest request) {
        JsonNode body = lifecycleService.initialize(request);
        URI location = URI.create("/tmf-api/productOrderingManagement/v4/productOrder/" + body.get("id").asText());
        return ResponseEntity.created(location).body(body);
    }

    @GetMapping("/productOrder")
    @Operation(
            summary = "List product orders",
            description = """
                    **Business Use Case**: Agent desktop order history.

                    **Dynamic Behavior**: Filters by `state`, `customerId` (matches
                    relatedParty[role=Customer]) and `category`.
                    """
    )
    public JsonNode listOrders(@RequestParam(required = false) String state,
                               @RequestParam(required = false) String customerId,
                               @RequestParam(required = false) String category) {
        return cpqService.listOrders(state, customerId, category);
    }

    @GetMapping("/productOrder/{id}")
    @Operation(
            summary = "Retrieve a product order by id",
            description = """
                    **Business Use Case**: Order detail page.

                    **Dynamic Behavior**: Returns the in-memory order shape when the id was
                    initialised via this endpoint, otherwise falls back to the static
                    corpus. 404 if neither resolves.
                    """
    )
    public JsonNode getOrder(@PathVariable String id) {
        return lifecycleService.retrieve(id);
    }

    @PatchMapping("/productOrder/{id}")
    @Operation(
            summary = "Enrich a product order",
            description = """
                    **Business Use Case**: Progressive enrichment as the order capture
                    workflow gathers more data — relatedParty (Customer, Payer, User),
                    place (installation address), productOrderItem (lines + characteristics),
                    notes, attachments, billing account, agreement references.

                    **Dynamic Behavior**:
                    - `relatedParty[]` entries are merged by `role` — providing a Payer
                      replaces the previous Payer, providing a new role appends.
                    - `place[]` accepts either an array or a single object.
                    - `productOrderItem[]` triggers a full recompute of duty-free totals,
                      tax items (VAT + SCT) and `orderTotalPrice[]`.
                    - `note[]` and `attachment[]` are appended; ids and `@type`s are filled in.
                    - Optional `state` field validates against the TMF622 state machine and
                      transitions the order accordingly.
                    """
    )
    public JsonNode enrich(@PathVariable String id,
                           @io.swagger.v3.oas.annotations.parameters.RequestBody(
                                   required = true,
                                   content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                           examples = {
                                                   @ExampleObject(name = "Add installation address + customer note",
                                                           summary = "Most common enrichment",
                                                           value = """
                                                                   {
                                                                     "description": "Customer prefers Saturday morning installation",
                                                                     "place": [{
                                                                       "id": "place-001",
                                                                       "role": "Installation Address",
                                                                       "streetNr": "42",
                                                                       "streetName": "Boğaziçi Caddesi",
                                                                       "city": "Istanbul",
                                                                       "stateOrProvince": "Istanbul",
                                                                       "postcode": "34000",
                                                                       "country": "TR",
                                                                       "geographicSubAddress": {
                                                                         "buildingName": "Block A",
                                                                         "subUnitNumber": "5",
                                                                         "subUnitType": "apartment",
                                                                         "levelNumber": "3",
                                                                         "levelType": "floor"
                                                                       },
                                                                       "@type": "GeographicAddress"
                                                                     }],
                                                                     "note": [
                                                                       {"author": "customer", "text": "Saturday 9am-12pm please"}
                                                                     ]
                                                                   }"""),
                                                   @ExampleObject(name = "Replace Payer with Organization",
                                                           summary = "Corporate Payer takes over",
                                                           value = """
                                                                   {
                                                                     "relatedParty": [{
                                                                       "id": "cust-2050",
                                                                       "name": "Demo Enterprise B.V.",
                                                                       "role": "Payer",
                                                                       "@type": "RelatedParty",
                                                                       "@referredType": "Organization"
                                                                     }]
                                                                   }"""),
                                                   @ExampleObject(name = "Replace items + recompute totals",
                                                           summary = "Swapping the order's products triggers full re-pricing",
                                                           value = """
                                                                   {
                                                                     "productOrderItem": [
                                                                       { "productOfferingId": "offer-pro-mobile", "quantity": 3, "discountPercentage": 15 }
                                                                     ]
                                                                   }"""),
                                                   @ExampleObject(name = "Move state to pending",
                                                           summary = "TMF622 state transition",
                                                           value = """
                                                                   {
                                                                     "state": "pending",
                                                                     "stateReason": "Awaiting credit check"
                                                                   }""")
                                           }))
                           @RequestBody Map<String, Object> patch) {
        return lifecycleService.enrich(id, patch);
    }

    @PostMapping("/productOrder/{id}/submit")
    @Operation(
            summary = "Submit a product order for fulfilment",
            description = """
                    **Business Use Case**: Final step of the capture flow — hand the order to
                    the downstream fulfilment pipeline. The response is the deepest payload
                    the sandbox produces: dozens of nested fields covering parties, pricing,
                    fulfilment milestones, attachments and external references.

                    **Dynamic Behavior**:
                    - `state` becomes `inProgress`; every line item state matches.
                    - `fulfillmentExecutionDetail.executionMilestone[]` is populated with
                      eight realistic milestones — validation, credit check, resource
                      reservation, billing setup, activation, shipment, installation,
                      welcome — each carrying its own scheduled / actual date and status.
                    - `note[]` is replaced with a richer system narrative (credit score band,
                      MSISDN allocation status).
                    - `attachment[]` is populated with order confirmation, terms,
                      installation ICS and welcome kit.
                    - `externalId[]` carries cross-system references (CRM, ERP, Billing,
                      Finance).
                    """
    )
    public JsonNode submit(@PathVariable String id) {
        return lifecycleService.submit(id, null);
    }

    @PostMapping("/productOrder/{id}/cancel")
    @Operation(
            summary = "Cancel a product order",
            description = """
                    **Business Use Case**: Short-circuit the order to `cancelled` and record
                    the reason.

                    **Dynamic Behavior**: Sets `state=cancelled` and echoes `reason` into
                    `cancellationReason` and `stateReason`. Works for both in-memory orders
                    created via POST and orders from the static corpus.
                    """
    )
    public JsonNode cancelOrder(@PathVariable String id,
                                @RequestParam(required = false) String reason) {
        String effectiveReason = reason == null ? "Cancelled by customer request" : reason;
        return lifecycleService.enrich(id, java.util.Map.of(
                "state", "cancelled",
                "stateReason", effectiveReason,
                "cancellationReason", effectiveReason,
                "cancellationDate", java.time.OffsetDateTime.now().toString()
        ));
    }

    @PatchMapping("/productOrder/{id}/customer")
    @Operation(
            summary = "Assign or replace the customer on an order",
            description = """
                    **Business Use Case**: Anonymous order is linked to a known customer
                    after sign-in or KYC verification.

                    **Dynamic Behavior**: Replaces the `relatedParty[role=Customer]` entry
                    (or appends one if missing). Echoes `customerId` and `customerName`.
                    """
    )
    public JsonNode assignCustomer(@PathVariable String id,
                                   @RequestParam String customerId,
                                   @RequestParam(required = false) String customerName) {
        return cpqService.assignCustomerToOrder(id, customerId, customerName);
    }

    @PatchMapping("/productOrder/{id}/shipment")
    @Operation(
            summary = "Update the shipping address on an order",
            description = """
                    **Business Use Case**: Customer corrects their delivery address before the
                    order ships.

                    **Dynamic Behavior**: Merges the supplied address fields into the order's
                    `shipment` object. Accepts arbitrary keys (`street`, `city`, `postalCode`,
                    `country`, `notes` …).
                    """
    )
    public JsonNode updateShipment(@PathVariable String id,
                                   @RequestBody Map<String, Object> address) {
        return cpqService.updateShipmentAddress(id, address);
    }

    @PostMapping("/productOrder/search")
    @Operation(
            summary = "Search orders with a criteria body",
            description = """
                    **Business Use Case**: Agent desktop / abandoned-cart workflow — search
                    by combinations of state, customer, category and date range.

                    **Dynamic Behavior**: Accepts `state`, `customerId`, `category`,
                    `fromDate`, `toDate` in the body.
                    """
    )
    public JsonNode searchOrders(@RequestBody Map<String, Object> criteria) {
        return cpqService.searchOrders(criteria == null ? Map.of() : criteria);
    }

    @GetMapping("/productOrder/abandoned")
    @Operation(
            summary = "List abandoned orders",
            description = """
                    **Business Use Case**: Win-back campaign input — orders that were
                    `acknowledged` but never progressed.

                    **Dynamic Behavior**: Filters the corpus to `state == acknowledged`,
                    optional `fromDate`, `toDate`, `channel`.
                    """
    )
    public JsonNode abandonedOrders(@RequestParam(required = false) String fromDate,
                                    @RequestParam(required = false) String toDate,
                                    @RequestParam(required = false) String channel) {
        return cpqService.listAbandonedOrders(fromDate, toDate, channel);
    }
}
