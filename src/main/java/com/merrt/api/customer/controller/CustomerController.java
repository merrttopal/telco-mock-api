package com.merrt.api.customer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.customer.dto.CustomerCreateRequest;
import com.merrt.api.customer.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import java.util.Map;

/**
 * TMF629 Customer Management.
 */
@RestController
@RequestMapping(
        path = "/tmf-api/customerManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE,
        consumes = { MediaType.APPLICATION_JSON_VALUE, MediaType.ALL_VALUE }
)
@Tag(name = "TMF629 Customer", description = "Customer profile management")
public class CustomerController {

    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    @PostMapping("/customer")
    @Operation(
            summary = "Create a customer (dynamic echo)",
            description = """
                    **Business Use Case**: Provisions a new customer record in BSS — used at the
                    end of onboarding flows in e-commerce, retail and call-center channels.

                    **Dynamic Behavior**:
                    - Generates `id` as `cust-<6-digit-random>`.
                    - Echoes `name`, `partyType`, `firstName`, `lastName`, `tradingName`,
                      `segment`, `country`, `preferredLanguage`, `status` (defaults to `ACTIVE`).
                    - Builds `contactMedium[]` automatically from the supplied `email` and
                      `phoneNumber`.
                    - `creationDate` and `lastUpdate` are regenerated to now.
                    """
    )
    public ResponseEntity<JsonNode> createCustomer(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = CustomerCreateRequest.class),
                            examples = {
                                    @ExampleObject(name = "Individual consumer",
                                            value = """
                                                    {
                                                      "name": "John Doe",
                                                      "partyType": "Individual",
                                                      "firstName": "John",
                                                      "lastName": "Doe",
                                                      "email": "john.doe@example.com",
                                                      "phoneNumber": "+90 555 123 4567",
                                                      "status": "ACTIVE",
                                                      "segment": "CONSUMER",
                                                      "country": "TR",
                                                      "preferredLanguage": "en"
                                                    }"""),
                                    @ExampleObject(name = "Organization (enterprise)",
                                            value = """
                                                    {
                                                      "name": "Acme Trading Co.",
                                                      "partyType": "Organization",
                                                      "tradingName": "Acme",
                                                      "email": "billing@acme.example",
                                                      "phoneNumber": "+90 212 555 0000",
                                                      "status": "ACTIVE",
                                                      "segment": "ENTERPRISE",
                                                      "country": "TR",
                                                      "preferredLanguage": "en"
                                                    }""")
                            }))
            @Valid @RequestBody CustomerCreateRequest request) {
        JsonNode body = service.createCustomer(request);
        URI location = URI.create("/tmf-api/customerManagement/v4/customer/" + body.get("id").asText());
        return ResponseEntity.created(location).body(body);
    }

    @GetMapping("/customer")
    @Operation(
            summary = "List customers",
            description = """
                    **Business Use Case**: Customer search in the agent desktop.

                    **Dynamic Behavior**: Optional filters: `status`, `segment`, `country`,
                    and `search` (matches against `name` and contact `emailAddress`,
                    case-insensitive substring).
                    """
    )
    public JsonNode listCustomers(@RequestParam(required = false) String status,
                                  @RequestParam(required = false) String segment,
                                  @RequestParam(required = false) String country,
                                  @RequestParam(required = false) String search) {
        return service.listCustomers(status, segment, country, search);
    }

    @GetMapping("/customer/{id}")
    @Operation(
            summary = "Retrieve a customer by id",
            description = "**Business Use Case**: Customer detail page. **Dynamic Behavior**: 404 on miss."
    )
    public JsonNode getCustomer(@PathVariable String id) {
        return service.getCustomer(id);
    }

    @PatchMapping("/customer/{id}")
    @Operation(
            summary = "Patch a customer (merge update)",
            description = """
                    **Business Use Case**: Self-care profile updates — change phone, segment,
                    preferred language, etc.

                    **Dynamic Behavior**: Merges every key in the body onto the existing
                    customer record. `lastUpdate` is regenerated to now. `statusReason` is
                    overwritten with an audit string. 404 if the customer id is unknown.
                    """
    )
    public JsonNode patchCustomer(@PathVariable String id,
                                  @RequestBody Map<String, Object> patch) {
        return service.patchCustomer(id, patch);
    }

    @DeleteMapping("/customer/{id}")
    @Operation(
            summary = "Delete (churn) a customer",
            description = """
                    **Business Use Case**: Right-to-be-forgotten or churn flow.

                    **Dynamic Behavior**: Marks the customer `CHURNED` with the supplied
                    `reason` and sets `deletedDate`. Original record is not removed from the
                    static corpus — the response reflects what a soft delete would look like.
                    """
    )
    public JsonNode deleteCustomer(@PathVariable String id,
                                   @RequestParam(required = false) String reason) {
        return service.deleteCustomer(id, reason);
    }

    @PostMapping("/customer/{id}/contactMedium")
    @Operation(
            summary = "Append a contact medium",
            description = """
                    **Business Use Case**: Add a new email or phone number to the customer
                    profile (e.g. after KYC verification).

                    **Dynamic Behavior**: Appends the supplied object to `contactMedium[]` and
                    sets `@type=ContactMedium` if not provided. Updates `lastUpdate`.
                    """
    )
    public JsonNode addContactMedium(@PathVariable String id,
                                     @RequestBody Map<String, Object> contact) {
        return service.addContactMedium(id, contact);
    }

    @GetMapping("/customer/byContactMedium")
    @Operation(
            summary = "Resolve a customer by email or phone",
            description = """
                    **Business Use Case**: Inbound contact-centre flow — look up the caller's
                    profile from the phone number they're calling from.

                    **Dynamic Behavior**: Matches case-insensitively against the
                    `contactMedium[].characteristic.emailAddress` and
                    `contactMedium[].characteristic.phoneNumber` fields. Provide at least one
                    of `email` or `phone`.
                    """
    )
    public JsonNode searchByContactMedium(@RequestParam(required = false) String email,
                                          @RequestParam(required = false) String phone) {
        return service.searchByContactMedium(email, phone);
    }
}
