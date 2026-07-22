package com.merrt.api.common.dynamic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.merrt.api.common.mock.JsonMockProvider;
import com.merrt.api.common.web.MockScenarioContext;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * High-level facade that orchestrates the three V2 dynamic capabilities:
 * <ol>
 *   <li><b>Echo / mirroring</b> — request fields are bound as template inputs.</li>
 *   <li><b>Calculated fields</b> — a domain-supplied {@link Computation}
 *       enriches the rendered tree with derived values (totals, taxes,
 *       lifecycle dates etc.).</li>
 *   <li><b>Conditional routing</b> — caller selects the template name
 *       (e.g. {@code "create"} vs {@code "create.declined"}) based on
 *       input — typically using a domain-specific decision service.</li>
 * </ol>
 *
 * <p>The builder also honours the active {@link com.merrt.api.common.model.MockScenario}
 * via {@link JsonMockProvider#resolve(String, String)} so a failure-mode header
 * short-circuits the response.</p>
 */
@Component
public class DynamicResponseBuilder {

    private final JsonMockProvider mockProvider;
    private final TemplateEngine templateEngine;
    private final ObjectMapper objectMapper;

    public DynamicResponseBuilder(JsonMockProvider mockProvider,
                                  TemplateEngine templateEngine,
                                  ObjectMapper objectMapper) {
        this.mockProvider = mockProvider;
        this.templateEngine = templateEngine;
        this.objectMapper = objectMapper;
    }

    /**
     * Render a dynamic response: load template, apply echoes, run computation.
     *
     * <p>Honours the active {@link com.merrt.api.common.model.MockScenario} — if a
     * non-success scenario is selected, throws via {@link JsonMockProvider#resolve}.</p>
     *
     * @param domain    mock-store domain (e.g. {@code "pcm/productOffering"})
     * @param operation operation file name without {@code .json} (e.g. {@code "get"})
     * @param request   request body or a synthesised bindings map; nullable
     * @param computation optional callback that mutates the rendered tree
     */
    public JsonNode build(String domain, String operation, Object request, Computation computation) {
        JsonNode template = mockProvider.resolve(domain, operation);
        Map<String, Object> bindings = toBindings(request);
        JsonNode rendered = templateEngine.render(template, bindings);
        if (computation != null && rendered instanceof ObjectNode obj) {
            computation.apply(obj, bindings);
        } else if (computation != null && rendered instanceof ArrayNode arr) {
            // Apply to each element when the template is an array
            for (JsonNode element : arr) {
                if (element instanceof ObjectNode objElement) {
                    computation.apply(objElement, bindings);
                }
            }
        }
        return rendered;
    }

    /** Overload that does not need a computation hook. */
    public JsonNode build(String domain, String operation, Object request) {
        return build(domain, operation, request, null);
    }

    /**
     * Render a strict success template (no scenario resolution).
     * Used when the controller wants to ignore the X-Mock-Scenario header
     * for this particular response (rare; mostly for echo endpoints).
     */
    public JsonNode buildSuccess(String domain, String operation, Object request, Computation computation) {
        JsonNode template = mockProvider.loadSuccess(domain, operation);
        Map<String, Object> bindings = toBindings(request);
        JsonNode rendered = templateEngine.render(template, bindings);
        if (computation != null && rendered instanceof ObjectNode obj) {
            computation.apply(obj, bindings);
        }
        return rendered;
    }

    /** Expose template engine for callers that need to render arbitrary fragments. */
    public TemplateEngine engine() {
        return templateEngine;
    }

    /** Expose mock provider for callers that need raw access. */
    public JsonMockProvider provider() {
        return mockProvider;
    }

    /** Helper for callers: get the active request id from the interceptor context. */
    public String requestId() {
        return MockScenarioContext.requestId();
    }


    @SuppressWarnings("unchecked")
    private Map<String, Object> toBindings(Object source) {
        if (source == null) return new HashMap<>();
        if (source instanceof Map<?, ?> map) {
            Map<String, Object> typed = new HashMap<>();
            map.forEach((k, v) -> typed.put(String.valueOf(k), v));
            return typed;
        }
        return objectMapper.convertValue(source,
                new com.fasterxml.jackson.core.type.TypeReference<>() {});
    }

    /**
     * Domain-supplied callback that mutates the rendered tree with computed
     * fields (totals, taxes, lifecycle dates, status decisions, etc.).
     */
    @FunctionalInterface
    public interface Computation extends BiConsumer<ObjectNode, Map<String, Object>> {
        @Override
        void accept(ObjectNode tree, Map<String, Object> bindings);

        default void apply(ObjectNode tree, Map<String, Object> bindings) {
            accept(tree, bindings);
        }
    }
}
