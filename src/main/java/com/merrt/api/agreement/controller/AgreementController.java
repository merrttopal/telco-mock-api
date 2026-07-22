package com.merrt.api.agreement.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.agreement.dto.AgreementCreateRequest;
import com.merrt.api.agreement.service.AgreementService;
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
 * TMF651 Agreement Management — contracts binding a customer to a set of
 * product offerings for a defined term.
 */
@RestController
@RequestMapping(
        path = "/tmf-api/agreementManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = { MediaType.APPLICATION_JSON_VALUE, MediaType.ALL_VALUE }
)
@Tag(name = "TMF651 Agreement", description = "Contractual agreements, terms and lifecycle")
public class AgreementController {

    private final AgreementService service;

    public AgreementController(AgreementService service) {
        this.service = service;
    }

    @PostMapping("/agreement")
    @Operation(
            summary = "Create an agreement (term computed dynamically)",
            description = """
                    **Business Use Case**: Persists the binding contract between a customer and
                    a set of product offerings. Used at the end of a successful CPQ → Order
                    flow.

                    **Dynamic Behavior**:
                    - Generates `id`, `documentNumber`, `initialDate`, `completionDate` and
                      `appliedTermMonths`.
                    - Computes `agreementPeriod.endDateTime` from the supplied `termMonths`
                      (default 12).
                    - Embeds an `agreementItem[]` entry per supplied `productOfferingId`,
                      with the offering name resolved against the PCM mock catalogue.
                    - Echoes `customerId`, `customerName`, `name`, `description`,
                      `agreementType`, `autoRenew`, `statementOfIntent`.
                    - Sets `status=active`.
                    """
    )
    public ResponseEntity<JsonNode> createAgreement(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = AgreementCreateRequest.class),
                            examples = {
                                    @ExampleObject(name = "24-month fibre agreement",
                                            value = """
                                                    {
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "name": "Fibre 24-month consumer agreement",
                                                      "description": "Bundle agreement covering fibre + voice for 24 months",
                                                      "agreementType": "ProductAgreement",
                                                      "termMonths": 24,
                                                      "autoRenew": true,
                                                      "productOfferingIds": ["offer-infinity-fiber"]
                                                    }"""),
                                    @ExampleObject(name = "36-month enterprise pool",
                                            value = """
                                                    {
                                                      "customerId": "cust-2050",
                                                      "customerName": "Demo Enterprise B.V.",
                                                      "name": "Enterprise Data Pool 36-month agreement",
                                                      "agreementType": "ProductAgreement",
                                                      "termMonths": 36,
                                                      "autoRenew": false,
                                                      "statementOfIntent": "B2B master service agreement",
                                                      "productOfferingIds": ["offer-enterprise-pool"]
                                                    }""")
                            }))
            @Valid @RequestBody AgreementCreateRequest request) {
        JsonNode body = service.create(request);
        URI location = URI.create("/tmf-api/agreementManagement/v4/agreement/" + body.get("id").asText());
        return ResponseEntity.created(location).body(body);
    }

    @GetMapping("/agreement")
    @Operation(
            summary = "List agreements",
            description = """
                    **Business Use Case**: Agreement history for the customer or the operator's
                    legal team.

                    **Dynamic Behavior**: Optional filters — `customerId` (matches
                    `engagedParty.id`), `status` (active | expired | terminated | cancelled),
                    `agreementType` (ProductAgreement | ServiceAgreement | ProductOfferingAgreement).
                    """
    )
    public JsonNode listAgreements(@RequestParam(required = false) String customerId,
                                   @RequestParam(required = false) String status,
                                   @RequestParam(required = false) String agreementType) {
        return service.list(customerId, status, agreementType);
    }

    @GetMapping("/agreement/{id}")
    @Operation(
            summary = "Retrieve an agreement by id",
            description = "**Business Use Case**: Agreement detail / e-signature page. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getAgreement(@PathVariable String id) {
        return service.get(id);
    }

    @PatchMapping("/agreement/{id}/state")
    @Operation(
            summary = "Update the lifecycle state of an agreement",
            description = """
                    **Business Use Case**: Cancel mid-term, terminate due to non-payment, or move
                    to `pendingRenewal` at end-of-term.

                    **Dynamic Behavior**: Validates the target `state` against the canonical
                    TMF651 set (initialized, approved, active, rejected, cancelled, terminated,
                    expired, pendingRenewal, retired). Returns 400 with a TMF body on invalid
                    state. Updates `statusChangeDate` and echoes the supplied `reason` into
                    `statusReason`.
                    """
    )
    public JsonNode patchAgreementState(@PathVariable String id,
                                        @RequestParam String state,
                                        @RequestParam(required = false) String reason) {
        return service.patchState(id, state, reason);
    }
}
