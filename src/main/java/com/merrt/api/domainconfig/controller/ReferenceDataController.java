package com.merrt.api.domainconfig.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.domainconfig.service.ReferenceDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping(path = "/tmf-api/referenceData/v1", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Reference Data", description = "Lookup catalogues: payment methods, currencies, countries, channels, segments, document types")
public class ReferenceDataController {

    private final ReferenceDataService service;

    public ReferenceDataController(ReferenceDataService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(
            summary = "List every supported reference data category",
            description = """
                    **Business Use Case**: Discovery endpoint that tells the caller which lookup
                    tables are available and how to access them.

                    **Dynamic Behavior**: Each entry includes the count of items currently in
                    the lookup and the path to retrieve them.
                    """
    )
    public Map<String, Object> catalog() {
        return service.catalog();
    }

    @GetMapping("/{type}")
    @Operation(
            summary = "List entries of a reference data type",
            description = """
                    **Business Use Case**: Drop-down population — front-office portals fetch the
                    full lookup for a category on page load.

                    **Dynamic Behavior**: Supports `code` (case-insensitive exact match) and
                    `activeOnly=true` to filter the response. Supported types: `paymentMethod`,
                    `currency`, `country`, `channel`, `marketSegment`, `documentType`.
                    """
    )
    public JsonNode list(@PathVariable String type,
                         @RequestParam(required = false) String code,
                         @RequestParam(required = false) Boolean activeOnly) {
        return service.list(type, code, activeOnly);
    }

    @GetMapping("/{type}/{id}")
    @Operation(
            summary = "Retrieve a single reference data entry by id or code",
            description = """
                    **Business Use Case**: Resolve a single lookup value, e.g. expand a
                    `currency` code on an invoice into its full name + symbol.

                    **Dynamic Behavior**: Matches either the synthetic `id` or the canonical
                    `code` field, case-insensitive. 404 with TMF body on miss.
                    """
    )
    public JsonNode get(@PathVariable String type, @PathVariable String id) {
        return service.get(type, id);
    }
}
