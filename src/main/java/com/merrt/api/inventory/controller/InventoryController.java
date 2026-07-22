package com.merrt.api.inventory.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * TMF637 Product Inventory — customer's installed/active products.
 */
@RestController
@RequestMapping(
        path = "/tmf-api/productInventory/v4",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@Tag(name = "TMF637 Product Inventory", description = "Customer assets and installed products")
public class InventoryController {

    private final InventoryService service;

    public InventoryController(InventoryService service) {
        this.service = service;
    }

    @GetMapping("/product")
    @Operation(
            summary = "List products in customer inventory",
            description = """
                    **Business Use Case**: The customer-360 view. Returns every product instance
                    the customer currently holds, with status (active, suspended, terminated)
                    and rich characteristics (MSISDN, data allowance, SLA targets).

                    **Dynamic Behavior**: Filters by `customerId` (relatedParty.id),
                    `status`, `productOffering.id` and `isBundle`. All optional.
                    """
    )
    public JsonNode listProducts(@RequestParam(required = false) String customerId,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(name = "productOffering.id", required = false) String productOfferingId,
                                 @RequestParam(required = false) Boolean isBundle) {
        return service.listProducts(customerId, status, productOfferingId, isBundle);
    }

    @GetMapping("/product/{id}")
    @Operation(
            summary = "Retrieve an installed product by id",
            description = "**Business Use Case**: Service detail page. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getProduct(@PathVariable String id) {
        return service.getProduct(id);
    }

    @PatchMapping("/product/{id}/status")
    @Operation(
            summary = "Update the lifecycle status of an installed product",
            description = """
                    **Business Use Case**: Customer-driven or operator-driven status transitions —
                    suspend due to non-payment, reactivate after settlement, terminate at end of
                    contract.

                    **Dynamic Behavior**:
                    - Validates `status` against the canonical TMF637 lifecycle:
                      created | pendingActive | active | suspended | aborted | terminated |
                      pendingTerminate | cancelled.
                    - `statusDate` regenerated to now.
                    - Echoes `reason` into `statusReason`.
                    - For `suspended` / `terminated`, the engine sets `suspendedDate` /
                      `terminationDate` to now.
                    """
    )
    public JsonNode updateStatus(@PathVariable String id,
                                 @RequestParam String status,
                                 @RequestParam(required = false) String reason) {
        return service.updateStatus(id, status, reason);
    }

    @PostMapping("/product")
    @Operation(
            summary = "Provision a new product instance",
            description = """
                    **Business Use Case**: Persist a new installed product after a fulfilment
                    workflow completes.

                    **Dynamic Behavior**: Generates `id` (`prod-asset-<uuid>`), `href`, sensible
                    defaults for `startDate`, `orderDate`, `productSerialNumber`. Echoes
                    `productOfferingId`, `customerId`, `customerName`, `billingAccountId`,
                    `name`, `description`, `status` (defaults to `created`).
                    """
    )
    public ResponseEntity<JsonNode> createProduct(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            examples = {
                                    @ExampleObject(name = "Fibre asset",
                                            value = """
                                                    {
                                                      "name": "Infinity Fiber Bundle (active)",
                                                      "description": "Active fibre installation",
                                                      "customerId": "cust-1001",
                                                      "customerName": "Demo Customer One",
                                                      "productOfferingId": "offer-infinity-fiber",
                                                      "billingAccountId": "bill-acct-1001",
                                                      "status": "active",
                                                      "isBundle": true
                                                    }"""),
                                    @ExampleObject(name = "Mobile SIM",
                                            value = """
                                                    {
                                                      "name": "Pro Mobile Plan 100GB",
                                                      "customerId": "cust-1077",
                                                      "customerName": "Demo Customer Two",
                                                      "productOfferingId": "offer-pro-mobile",
                                                      "billingAccountId": "bill-acct-1077",
                                                      "status": "active"
                                                    }""")
                            }))
            @RequestBody Map<String, Object> request) {
        JsonNode body = service.createProduct(request);
        URI location = URI.create("/tmf-api/productInventory/v4/product/" + body.get("id").asText());
        return ResponseEntity.created(location).body(body);
    }

    @DeleteMapping("/product/{id}")
    @Operation(
            summary = "Delete (terminate) a product instance",
            description = """
                    **Business Use Case**: End-of-life a customer's product. The operation is
                    soft — the product is marked `terminated` with `terminationDate` and the
                    supplied `reason`.

                    **Dynamic Behavior**: 404 with TMF body on miss. Reason defaults to
                    "Product deleted via API".
                    """
    )
    public JsonNode deleteProduct(@PathVariable String id,
                                  @RequestParam(required = false) String reason) {
        return service.deleteProduct(id, reason);
    }

    @PatchMapping("/product/{id}/characteristic")
    @Operation(
            summary = "Add or update product characteristics",
            description = """
                    **Business Use Case**: Update dynamic attributes — change a data
                    allowance, flip a feature flag, set a new SLA target.

                    **Dynamic Behavior**: Replaces values of existing characteristics with the
                    same `name`, appends new ones otherwise. Body is an array of
                    `{name, value, valueType}` objects.
                    """
    )
    public JsonNode patchCharacteristics(@PathVariable String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            examples = {
                                    @ExampleObject(name = "Upgrade data allowance",
                                            value = """
                                                    [
                                                      { "name": "dataAllowance", "value": 200, "valueType": "Number" },
                                                      { "name": "is5gEnabled",   "value": true, "valueType": "Boolean" }
                                                    ]"""),
                                    @ExampleObject(name = "Add new MSISDN characteristic",
                                            value = """
                                                    [
                                                      { "name": "msisdn", "value": "+90 555 000 1234", "valueType": "String" }
                                                    ]""")
                            }))
            @RequestBody List<Map<String, Object>> characteristics) {
        return service.patchCharacteristics(id, characteristics);
    }

    @GetMapping("/product/byBillingAccount/{billingAccountId}")
    @Operation(
            summary = "List products attached to a billing account",
            description = """
                    **Business Use Case**: Account-level support view — show every product
                    drawing from a given billing account.

                    **Dynamic Behavior**: Filters the corpus by `billingAccount.id`. Optional
                    `status` further restricts the result set.
                    """
    )
    public JsonNode listByBillingAccount(@PathVariable String billingAccountId,
                                         @RequestParam(required = false) String status) {
        return service.listByBillingAccount(billingAccountId, status);
    }

    @GetMapping("/product/byCharacteristic")
    @Operation(
            summary = "Search products by characteristic value",
            description = """
                    **Business Use Case**: Resolve a phone number (MSISDN) to its product
                    instance, or find every product whose `is5gEnabled` is true.

                    **Dynamic Behavior**: Requires the `name` query param. Optional `value`
                    narrows the match further. Both are case-insensitive.
                    """
    )
    public JsonNode searchByCharacteristic(@RequestParam String name,
                                           @RequestParam(required = false) String value) {
        return service.searchByCharacteristic(name, value);
    }
}
