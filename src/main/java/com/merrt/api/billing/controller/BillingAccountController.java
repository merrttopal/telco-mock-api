package com.merrt.api.billing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.billing.service.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * TMF666 Account Management — Billing Accounts.
 */
@RestController
@RequestMapping(
        path = "/tmf-api/accountManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@Tag(name = "TMF666 Billing Account", description = "Billing accounts, balances and payment plans")
public class BillingAccountController {

    private final BillingService service;

    public BillingAccountController(BillingService service) {
        this.service = service;
    }

    @GetMapping("/billingAccount")
    @Operation(
            summary = "List billing accounts",
            description = """
                    **Business Use Case**: Lists billing accounts visible to the caller. Used by
                    the agent desktop and by self-care.

                    **Dynamic Behavior**: Filters by `customerId` (relatedParty.id), `state`
                    (active | suspended | closed) and `accountType` (Consumer | Enterprise).
                    """
    )
    public JsonNode listAccounts(@RequestParam(required = false) String customerId,
                                 @RequestParam(required = false) String state,
                                 @RequestParam(required = false) String accountType) {
        return service.listAccounts(customerId, state, accountType);
    }

    @GetMapping("/billingAccount/{id}")
    @Operation(
            summary = "Retrieve a billing account by id",
            description = "**Business Use Case**: Account detail page. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getAccount(@PathVariable String id) {
        return service.getAccount(id);
    }
}
