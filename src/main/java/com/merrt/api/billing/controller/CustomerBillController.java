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
 * TMF678 Customer Bill Management — invoices and bill history.
 */
@RestController
@RequestMapping(
        path = "/tmf-api/customerBillManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@Tag(name = "TMF678 Customer Bill", description = "Invoices, bill periods and balances")
public class CustomerBillController {

    private final BillingService service;

    public CustomerBillController(BillingService service) {
        this.service = service;
    }

    @GetMapping("/customerBill")
    @Operation(
            summary = "List customer bills",
            description = """
                    **Business Use Case**: Self-care bill history page; agent collections workflow.

                    **Dynamic Behavior**:
                    - Filters: `customerId` (relatedParty.id), `state` (new | settled |
                      partiallyPaid | onHold).
                    - Date range: `fromDate` / `toDate` (ISO date) restricts by `billDate`.
                    """
    )
    public JsonNode listBills(@RequestParam(required = false) String customerId,
                              @RequestParam(required = false) String state,
                              @RequestParam(required = false) String fromDate,
                              @RequestParam(required = false) String toDate) {
        return service.listBills(customerId, state, fromDate, toDate);
    }

    @GetMapping("/customerBill/{id}")
    @Operation(
            summary = "Retrieve a customer bill by id",
            description = "**Business Use Case**: Invoice detail and PDF download anchor. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getBill(@PathVariable String id) {
        return service.getBill(id);
    }
}
