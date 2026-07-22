package com.merrt.api.payment.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Payment Method Management — list and fetch tokenised methods.
 *
 * <p>Mounted as a sub-tree of the TMF676 surface; methods are tokenised on
 * file (no raw PAN ever stored).</p>
 */
@RestController
@RequestMapping(
        path = "/tmf-api/paymentMethodManagement/v1",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@Tag(name = "TMF676 PaymentMethod", description = "Tokenised payment instruments on file")
public class PaymentMethodController {

    private final PaymentService service;

    public PaymentMethodController(PaymentService service) {
        this.service = service;
    }

    @GetMapping("/paymentMethod")
    @Operation(
            summary = "List payment methods on file",
            description = """
                    **Business Use Case**: Self-care portal — manage saved cards and bank
                    accounts.

                    **Dynamic Behavior**: Filters by `customerId` (matches relatedParty[role=Owner])
                    and `status` (ACTIVE | SUSPENDED | EXPIRED). All cards in the mock corpus are
                    tokenised; only masked numbers and last-four digits are exposed.
                    """
    )
    public JsonNode listPaymentMethods(@RequestParam(required = false) String customerId,
                                       @RequestParam(required = false) String status) {
        return service.listPaymentMethods(customerId, status);
    }

    @GetMapping("/paymentMethod/{id}")
    @Operation(
            summary = "Retrieve a payment method by id",
            description = "**Business Use Case**: Method detail. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getPaymentMethod(@PathVariable String id) {
        return service.getPaymentMethod(id);
    }
}
