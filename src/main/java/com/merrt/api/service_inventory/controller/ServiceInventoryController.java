package com.merrt.api.service_inventory.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.service_inventory.service.ServiceInventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * TMF640 Service Inventory + activation actions.
 *
 * <p>Distinguishes Customer-Facing Services (CFS) from Resource-Facing Services
 * (RFS) — both are exposed through this surface.</p>
 */
@RestController
@RequestMapping(
        path = "/tmf-api/serviceInventoryManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@Tag(name = "TMF640 Service Inventory", description = "Customer-facing + resource-facing service instances")
public class ServiceInventoryController {

    private final ServiceInventoryService service;

    public ServiceInventoryController(ServiceInventoryService service) {
        this.service = service;
    }

    @GetMapping("/service")
    @Operation(
            summary = "List services",
            description = """
                    **Business Use Case**: Operations view — every active service instance
                    backing a customer's product (CFS), plus the supporting resource-facing
                    services (RFS) where applicable.

                    **Dynamic Behavior**: Filters by `customerId` (relatedParty.id), `state`
                    (active | inactive | terminated | …), `serviceType`
                    (CustomerFacingService | ResourceFacingService).
                    """
    )
    public JsonNode listServices(@RequestParam(required = false) String customerId,
                                 @RequestParam(required = false) String state,
                                 @RequestParam(required = false) String serviceType) {
        return service.listServices(customerId, state, serviceType);
    }

    @GetMapping("/service/{id}")
    @Operation(
            summary = "Retrieve a service by id",
            description = """
                    **Business Use Case**: Service detail page — characteristics, supporting
                    services, activation timestamps.

                    **Dynamic Behavior**: 404 with TMF body on miss.
                    """
    )
    public JsonNode getService(@PathVariable String id) {
        return service.getService(id);
    }

    @PostMapping("/service/{id}/activate")
    @Operation(
            summary = "Activate a service",
            description = """
                    **Business Use Case**: Provision the service — analogous to a network
                    side activation request. Transitions the service to `active` and sets
                    `isServiceEnabled=true`.

                    **Dynamic Behavior**: Updates `state`, `stateChangeDate`, `stateReason`,
                    `isServiceEnabled`. Returns the resulting service object.
                    """
    )
    public JsonNode activate(@PathVariable String id) {
        return service.activate(id);
    }

    @PostMapping("/service/{id}/deactivate")
    @Operation(
            summary = "Deactivate a service",
            description = """
                    **Business Use Case**: Temporarily suspend a service (e.g. for payment
                    issues). Transitions the service to `inactive`.

                    **Dynamic Behavior**: Echoes the supplied `reason` into `stateReason`. Sets
                    `isServiceEnabled=false`.
                    """
    )
    public JsonNode deactivate(@PathVariable String id,
                               @RequestParam(required = false) String reason) {
        return service.deactivate(id, reason);
    }

    @PatchMapping("/service/{id}/state")
    @Operation(
            summary = "Move a service through the canonical TMF640 state machine",
            description = """
                    **Business Use Case**: Move from `designed` → `reserved` → `inactive` →
                    `active`, or short-circuit to `terminated`.

                    **Dynamic Behavior**: Validates `state` is one of `feasibilityChecked,
                    designed, reserved, inactive, active, terminated`. Updates
                    `stateChangeDate`, echoes `reason` into `stateReason`. Returns 400 on
                    invalid target state.
                    """
    )
    public JsonNode patchState(@PathVariable String id,
                               @RequestParam String state,
                               @RequestParam(required = false) String reason) {
        return service.changeState(id, state, reason, "active".equals(state));
    }
}
