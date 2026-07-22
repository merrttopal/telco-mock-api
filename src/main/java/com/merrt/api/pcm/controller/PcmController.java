package com.merrt.api.pcm.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.pcm.service.PcmService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * TMF620 Product Catalog Management — read-side surface.
 *
 * <p>Exposes Catalog, Category, ProductOffering, ProductSpecification and
 * ProductOfferingPrice resources. Query parameters mirror canonical TMF620
 * filter semantics; missing parameters return the full collection.</p>
 */
@RestController
@RequestMapping(
        path = "/tmf-api/productCatalogManagement/v4",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@Tag(name = "TMF620 Product Catalog", description = "Catalogs, Categories, Product Offerings, Specifications and Prices")
public class PcmController {

    private final PcmService service;

    public PcmController(PcmService service) {
        this.service = service;
    }


    @GetMapping("/catalog")
    @Operation(
            summary = "List catalogs",
            description = """
                    **Business Use Case**: Returns the full set of product catalogs available on the
                    merrt.com.tr commercial portfolio. Front-office portals call this first to render
                    the catalog selector.

                    **Dynamic Behavior**:
                    - The `lastUpdate` timestamp on each catalog is regenerated on every call (`{{__now}}`).
                    - Optional `lifecycleStatus` and `catalogType` query parameters filter the list
                      in-memory; both are case-insensitive.
                    - When the `X-Mock-Scenario` header is set to a failure value, the response is
                      replaced with the matching TMF630 error body.
                    """,
            responses = @ApiResponse(responseCode = "200", description = "Filtered catalog list",
                    content = @Content(mediaType = "application/json", schema = @Schema(type = "array")))
    )
    public JsonNode listCatalogs(
            @Parameter(description = "Filter by lifecycle status, e.g. ACTIVE, LAUNCHED, RETIRED")
            @RequestParam(required = false) String lifecycleStatus,
            @Parameter(description = "Filter by catalog type, e.g. Product, Service")
            @RequestParam(required = false) String catalogType) {
        return service.listCatalogs(lifecycleStatus, catalogType);
    }

    @GetMapping("/catalog/{id}")
    @Operation(
            summary = "Retrieve a catalog by id",
            description = """
                    **Business Use Case**: Fetches a single catalog with its categories embedded
                    as `CategoryRef[]`. Used by the catalog detail page in the agent desktop.

                    **Dynamic Behavior**:
                    - 404 if `id` does not match any catalog in the mock corpus.
                    - `lastUpdate` is freshly generated.
                    - Honours `X-Mock-Scenario` for failure injection.
                    """
    )
    public JsonNode getCatalog(@PathVariable String id) {
        return service.getCatalog(id);
    }


    @GetMapping("/category")
    @Operation(
            summary = "List categories",
            description = """
                    **Business Use Case**: Returns the hierarchical list of categories (e.g.
                    Postpaid Plans, Fibre Broadband). Used by the catalog navigator UI.

                    **Dynamic Behavior**:
                    - Filters: `lifecycleStatus`, `parentId`. Pass `parentId=` empty to fetch root categories.
                    - `lastUpdate` regenerated per call.
                    - `X-Mock-Scenario` switches to failure body.
                    """
    )
    public JsonNode listCategories(
            @RequestParam(required = false) String lifecycleStatus,
            @RequestParam(required = false) String parentId) {
        return service.listCategories(lifecycleStatus, parentId);
    }

    @GetMapping("/category/{id}")
    @Operation(
            summary = "Retrieve a category by id",
            description = """
                    **Business Use Case**: Returns a single category including its child
                    `productOffering[]` references for drill-down navigation.

                    **Dynamic Behavior**: 404 on miss; `lastUpdate` is fresh; scenario header respected.
                    """
    )
    public JsonNode getCategory(@PathVariable String id) {
        return service.getCategory(id);
    }


    @GetMapping("/productOffering")
    @Operation(
            summary = "List product offerings",
            description = """
                    **Business Use Case**: The hot endpoint for self-care, e-commerce and CRM —
                    returns every sellable product offering with its references to category, price
                    and specification.

                    **Dynamic Behavior**:
                    - Filters: `lifecycleStatus`, `category.id`, `marketSegment.id`, `isBundle`.
                      All are evaluated in-memory against the JSON corpus.
                    - The `lastUpdate` field is regenerated on each call.
                    - Returns 8 generic offerings spanning fibre, postpaid mobile, prepaid mobile,
                      roaming and enterprise pools.
                    """
    )
    public JsonNode listProductOfferings(
            @RequestParam(required = false) String lifecycleStatus,
            @RequestParam(name = "category.id", required = false) String categoryId,
            @RequestParam(name = "marketSegment.id", required = false) String marketSegmentId,
            @RequestParam(required = false) Boolean isBundle) {
        return service.listProductOfferings(lifecycleStatus, categoryId, marketSegmentId, isBundle);
    }

    @GetMapping("/productOffering/{id}")
    @Operation(
            summary = "Retrieve a product offering by id",
            description = """
                    **Business Use Case**: Returns a complete TMF620 ProductOffering object —
                    used by the product detail page, the CPQ flow and order-capture workflows.

                    **Dynamic Behavior**:
                    - 404 with a TMF630 error body if the offering id is unknown.
                    - `lastUpdate` regenerated.
                    - `X-Mock-Scenario` can simulate `timeout`, `service-unavailable` etc.
                    """
    )
    public JsonNode getProductOffering(@PathVariable String id) {
        return service.getProductOffering(id);
    }


    @GetMapping("/productSpecification")
    @Operation(
            summary = "List product specifications",
            description = """
                    **Business Use Case**: Returns the technical blueprints behind each commercial
                    offering — characteristics, valueTypes and allowed values.

                    **Dynamic Behavior**: Filters by `lifecycleStatus` and `brand`. `lastUpdate`
                    regenerated; scenario header honoured.
                    """
    )
    public JsonNode listProductSpecifications(
            @RequestParam(required = false) String lifecycleStatus,
            @RequestParam(required = false) String brand) {
        return service.listProductSpecifications(lifecycleStatus, brand);
    }

    @GetMapping("/productSpecification/{id}")
    @Operation(
            summary = "Retrieve a product specification by id",
            description = """
                    **Business Use Case**: Returns the full specification document including all
                    `productSpecCharacteristic[]` configurable options.

                    **Dynamic Behavior**: 404 on miss; lastUpdate fresh; scenario header respected.
                    """
    )
    public JsonNode getProductSpecification(@PathVariable String id) {
        return service.getProductSpecification(id);
    }


    @GetMapping("/productOfferingPrice")
    @Operation(
            summary = "List product offering prices",
            description = """
                    **Business Use Case**: Returns the price catalogue. Used by the CPQ quote
                    calculator as the source of truth for unit prices.

                    **Dynamic Behavior**: Filters by `lifecycleStatus` and `priceType`
                    (recurring | oneTime | usage). Scenario header honoured.
                    """
    )
    public JsonNode listProductOfferingPrices(
            @RequestParam(required = false) String lifecycleStatus,
            @RequestParam(required = false) String priceType) {
        return service.listProductOfferingPrices(lifecycleStatus, priceType);
    }

    @GetMapping("/productOfferingPrice/{id}")
    @Operation(
            summary = "Retrieve a product offering price by id",
            description = """
                    **Business Use Case**: Returns a single price record (Money + recurring period).
                    The CPQ engine fetches this when calculating order totals.

                    **Dynamic Behavior**: 404 on miss; scenario header respected.
                    """
    )
    public JsonNode getProductOfferingPrice(@PathVariable String id) {
        return service.getProductOfferingPrice(id);
    }
}
