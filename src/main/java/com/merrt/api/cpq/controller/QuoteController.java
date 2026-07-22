package com.merrt.api.cpq.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.cpq.dto.EligibilityRequest;
import com.merrt.api.cpq.dto.QuoteRequest;
import com.merrt.api.cpq.service.CpqService;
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

/**
 * TMF648 Quote Management — the CPQ pricing and eligibility surface.
 */
@RestController
@RequestMapping(
        path = "/tmf-api/quoteManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = { MediaType.APPLICATION_JSON_VALUE, MediaType.ALL_VALUE }
)
@Tag(name = "TMF648 Quote", description = "Quote calculation, validation and eligibility")
public class QuoteController {

    private final CpqService service;

    public QuoteController(CpqService service) {
        this.service = service;
    }

    @PostMapping("/quote/calculate")
    @Operation(
            summary = "Calculate a quote (dynamic pricing)",
            description = """
                    The hot path of any CPQ flow — submit a list of product offerings +
                    quantities, get a fully-priced TMF648 Quote back with line totals,
                    VAT and a grand total.
                    
                    **Try-it-out**: pick any example from the dropdown below.
                    
                    **Dynamic behaviour**:
                    - Each line's unit price is looked up from the PCM catalog by
                      `productOfferingId`; `overrideUnitPrice` wins when set.
                    - `lineTotal = quantity × unitPrice × (1 - discountPercentage/100)`.
                    - 20% VAT applied to recurring and one-time subtotals separately.
                    - `customerId`, `customerName`, `channel`, `marketSegment` are mirrored
                      into the response. `id` and `quoteDate` are generated.
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = QuoteRequest.class),
                            examples = {
                                    @ExampleObject(name = "1 × Infinity Fiber Bundle",
                                            summary = "Single line, recurring offering",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "channel": "channel-online",
                                                      "marketSegment": "segment-consumer",
                                                      "currency": "TRY",
                                                      "quoteItem": [
                                                        { "productOfferingId": "offer-infinity-fiber", "quantity": 1, "action": "add" }
                                                      ]
                                                    }"""),
                                    @ExampleObject(name = "Fiber + 2 × Pro Mobile (10% discount)",
                                            summary = "Bundle + line discount → priceAlteration",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "currency": "TRY",
                                                      "quoteItem": [
                                                        { "productOfferingId": "offer-infinity-fiber", "quantity": 1 },
                                                        { "productOfferingId": "offer-pro-mobile",     "quantity": 2, "discountPercentage": 10 }
                                                      ]
                                                    }"""),
                                    @ExampleObject(name = "Enterprise data pool",
                                            summary = "Enterprise segment, recurring quarterly fee",
                                            value = """
                                                    {
                                                      "customerId": "cust-2050",
                                                      "customerName": "Demo Enterprise B.V.",
                                                      "channel": "channel-b2b",
                                                      "marketSegment": "segment-enterprise",
                                                      "currency": "TRY",
                                                      "quoteItem": [
                                                        { "productOfferingId": "offer-enterprise-pool", "quantity": 1 }
                                                      ]
                                                    }"""),
                                    @ExampleObject(name = "One-time prepaid top-up",
                                            summary = "Pure oneTime priceType — separate one-time totals",
                                            value = """
                                                    {
                                                      "customerId": "cust-1077",
                                                      "customerName": "Demo Customer Two",
                                                      "currency": "TRY",
                                                      "quoteItem": [
                                                        { "productOfferingId": "offer-flex-prepaid", "quantity": 3 }
                                                      ]
                                                    }""")
                            }))
    )
    public JsonNode calculate(@Valid @RequestBody QuoteRequest request) {
        return service.calculate(request);
    }

    @PostMapping("/quote/validate")
    @Operation(
            summary = "Validate a quote",
            description = """
                    **Business Use Case**: Light pre-submit validation — verifies that mandatory
                    fields are populated and that every line item has a valid product offering id
                    and a positive quantity.

                    **Dynamic Behavior**:
                    - Returns `valid: true` when every check passes.
                    - Returns `valid: false` with a populated `issues[]` array describing each
                      violation. The mock does NOT execute deeper semantic checks
                      (catalog membership, availability) — those belong in real CPQ engines.
                    """
    )
    public JsonNode validate(@RequestBody QuoteRequest request) {
        return service.validate(request);
    }

    @PostMapping("/quote/eligibility")
    @Operation(
            summary = "Evaluate quote eligibility",
            description = """
                    Pre-quote feasibility check — given a customer profile and a list of
                    candidate offerings, returns per-offering eligibility with a coded reason.
                    
                    **Rule chain (per offering, first match wins)**:
                    - `customerAge < 18` → blocked, code `AGE-RESTRICTION`
                    - `customerStatus = CHURNED` → blocked, code `CUSTOMER-CHURNED`
                    - `documentAttached = false` → blocked, code `DOCUMENT-MISSING`
                    - Otherwise → eligible, code `ELIGIBLE`
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            examples = {
                                    @ExampleObject(name = "Eligible adult",
                                            summary = "All rules pass → ELIGIBLE",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "customerAge": 35,
                                                      "customerStatus": "ACTIVE",
                                                      "documentAttached": true,
                                                      "country": "TR",
                                                      "productOfferingIds": ["offer-infinity-fiber","offer-pro-mobile"]
                                                    }"""),
                                    @ExampleObject(name = "Minor → AGE-RESTRICTION",
                                            summary = "Customer below 18 → blocked",
                                            value = """
                                                    {
                                                      "customerId": "cust-minor-001",
                                                      "customerName": "Underage Test",
                                                      "customerAge": 16,
                                                      "documentAttached": true,
                                                      "productOfferingIds": ["offer-pro-mobile"]
                                                    }"""),
                                    @ExampleObject(name = "Missing document → DOCUMENT-MISSING",
                                            summary = "Identity document not attached → blocked",
                                            value = """
                                                    {
                                                      "customerId": "cust-1077",
                                                      "customerName": "Demo Customer Two",
                                                      "customerAge": 28,
                                                      "documentAttached": false,
                                                      "productOfferingIds": ["offer-enterprise-pool"]
                                                    }"""),
                                    @ExampleObject(name = "Churned customer → CUSTOMER-CHURNED",
                                            summary = "Customer must re-onboard before purchasing",
                                            value = """
                                                    {
                                                      "customerId": "cust-9501",
                                                      "customerAge": 40,
                                                      "customerStatus": "CHURNED",
                                                      "documentAttached": true,
                                                      "productOfferingIds": ["offer-standard-mobile"]
                                                    }""")
                            }))
    )
    public JsonNode eligibility(@Valid @RequestBody EligibilityRequest request) {
        return service.evaluateEligibility(request);
    }

    @GetMapping("/quote")
    @Operation(
            summary = "List quotes",
            description = """
                    **Business Use Case**: Quote history page in the agent desktop.

                    **Dynamic Behavior**: Filters by `state` (e.g. approved, accepted, pending)
                    and `customerId` (matches relatedParty[role=Customer]).
                    """
    )
    public JsonNode listQuotes(@RequestParam(required = false) String state,
                               @RequestParam(required = false) String customerId) {
        return service.listQuotes(state, customerId);
    }

    @GetMapping("/quote/{id}")
    @Operation(
            summary = "Retrieve a quote by id",
            description = "**Business Use Case**: Quote detail page. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getQuote(@PathVariable String id) {
        return service.getQuote(id);
    }

    @PostMapping("/quote")
    @Operation(
            summary = "Create a draft quote (persisted-style POST)",
            description = """
                    **Business Use Case**: Save a quote for follow-up while the customer
                    decides. Same dynamic computation as `/quote/calculate` but the response
                    state is `inProgress` instead of `approved`.

                    **Dynamic Behavior**: Generates `id`, `quoteDate`, `validFor` and a full
                    `quoteItem[]` + `quoteTotalPrice[]` from the request lines.
                    """
    )
    public ResponseEntity<JsonNode> createQuote(@Valid @RequestBody QuoteRequest request) {
        JsonNode body = service.createDraftQuote(request);
        URI location = URI.create("/tmf-api/quoteManagement/v4/quote/" + body.get("id").asText());
        return ResponseEntity.created(location).body(body);
    }

    @PostMapping("/quote/{id}/accept")
    @Operation(
            summary = "Accept a quote",
            description = """
                    **Business Use Case**: Customer-side acceptance. Transitions the quote to
                    `accepted` and records the reason on `stateReason`.
                    """
    )
    public JsonNode acceptQuote(@PathVariable String id,
                                @RequestParam(required = false) String reason) {
        return service.acceptQuote(id, reason);
    }

    @PostMapping("/quote/{id}/reject")
    @Operation(
            summary = "Reject a quote",
            description = """
                    **Business Use Case**: Customer-side rejection or agent-side withdrawal.
                    Transitions the quote to `rejected` with the supplied reason captured on
                    `stateReason`.
                    """
    )
    public JsonNode rejectQuote(@PathVariable String id,
                                @RequestParam(required = false) String reason) {
        return service.rejectQuote(id, reason);
    }

    @PatchMapping("/quote/{id}/state")
    @Operation(
            summary = "Move a quote through the TMF648 state machine",
            description = """
                    **Business Use Case**: Generic state transition — advance from `inProgress`
                    to `approved`, mark `expired`, etc.

                    **Dynamic Behavior**: Validates the target `state` against the canonical
                    set (`inProgress, approved, pending, accepted, rejected, cancelled,
                    expired`). Returns 400 with a TMF body for unknown values. Echoes
                    `reason` into `stateReason`.
                    """
    )
    public JsonNode patchQuoteState(@PathVariable String id,
                                    @RequestParam String state,
                                    @RequestParam(required = false) String reason) {
        return service.updateQuoteState(id, state, reason);
    }
}
