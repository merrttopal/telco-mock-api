package com.merrt.api.common.mock;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.merrt.api.common.exception.MockResourceNotFoundException;
import com.merrt.api.common.exception.MockScenarioException;
import com.merrt.api.common.model.MockScenario;
import com.merrt.api.common.web.MockScenarioContext;
import com.merrt.api.config.MerrtMockProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads JSON mock payloads from the classpath, applying the active
 * {@link MockScenario} resolution policy.
 *
 * <h3>File layout</h3>
 * <pre>
 *   mocks/&lt;domain&gt;/&lt;operation&gt;.json                  - default success body
 *   mocks/&lt;domain&gt;/&lt;operation&gt;.&lt;scenario&gt;.json     - domain-specific scenario body
 *   mocks/_scenarios/&lt;scenario&gt;.json                  - generic fallback for a scenario
 * </pre>
 *
 * <h3>Resolution order</h3>
 * <ol>
 *   <li>If scenario is {@code SUCCESS}, load {@code mocks/&lt;domain&gt;/&lt;operation&gt;.json}.</li>
 *   <li>Otherwise try {@code mocks/&lt;domain&gt;/&lt;operation&gt;.&lt;scenario&gt;.json};
 *       if present, throw {@link MockScenarioException} carrying that body.</li>
 *   <li>Otherwise try {@code mocks/_scenarios/&lt;scenario&gt;.json}; if present,
 *       throw {@link MockScenarioException} with the generic body.</li>
 *   <li>Otherwise throw a bodyless {@link MockScenarioException} — the
 *       global exception handler emits a synthesized error.</li>
 * </ol>
 *
 * <p>{@link MockScenario#TIMEOUT} additionally sleeps for the configured
 * {@code merrt.mock.timeout-delay-ms} before failing.</p>
 */
@Service
public class JsonMockProvider {

    private static final Logger log = LoggerFactory.getLogger(JsonMockProvider.class);

    private final ObjectMapper objectMapper;
    private final String basePath;
    private final boolean cacheEnabled;
    private final long timeoutDelayMs;
    private final Map<String, JsonNode> cache = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong cacheHits = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong cacheMisses = new java.util.concurrent.atomic.AtomicLong();

    public JsonMockProvider(ObjectMapper objectMapper, MerrtMockProperties properties) {
        this.objectMapper = objectMapper;
        this.basePath = trimSlashes(properties.mock().basePath());
        this.cacheEnabled = properties.mock().cacheEnabled();
        this.timeoutDelayMs = properties.mock().timeoutDelayMs();
    }

    /** Returns the base path on the classpath under which mock JSON files are served. */
    public String getBasePath() {
        return basePath;
    }

    /** Diagnostic — number of distinct templates currently in the cache. */
    public int getCacheSize() {
        return cache.size();
    }

    /** Diagnostic — cumulative cache hits since startup. */
    public long getCacheHits() {
        return cacheHits.get();
    }

    /** Diagnostic — cumulative cache misses since startup. */
    public long getCacheMisses() {
        return cacheMisses.get();
    }

    /** Diagnostic — snapshot of the keys currently cached. */
    public java.util.Set<String> cachedKeys() {
        return java.util.Set.copyOf(cache.keySet());
    }

    /** Drop everything from the cache. Next call will re-read each template from the classpath. */
    public int clearCache() {
        int size = cache.size();
        cache.clear();
        cacheHits.set(0);
        cacheMisses.set(0);
        return size;
    }

    /** Loads the success JSON for the given domain/operation as a generic tree. */
    public JsonNode loadSuccess(String domain, String operation) {
        String path = "%s/%s/%s.json".formatted(basePath, domain, operation);
        return readTree(path)
                .orElseThrow(() -> new IllegalStateException("Missing mock file: " + path));
    }

    /** Loads the success JSON and binds it to the supplied type. */
    public <T> T loadSuccess(String domain, String operation, Class<T> type) {
        return objectMapper.convertValue(loadSuccess(domain, operation), type);
    }

    /** Loads the success JSON and binds it to the supplied {@link TypeReference}. */
    public <T> T loadSuccess(String domain, String operation, TypeReference<T> typeRef) {
        return objectMapper.convertValue(loadSuccess(domain, operation), typeRef);
    }

    /**
     * Loads a domain object honouring the active scenario.
     *
     * <p>For {@code SUCCESS} this returns the parsed body. For any failure
     * scenario this throws a {@link MockScenarioException}.</p>
     */
    public JsonNode resolve(String domain, String operation) {
        MockScenario scenario = MockScenarioContext.current();
        if (scenario == MockScenario.SUCCESS) {
            return loadSuccess(domain, operation);
        }

        applyArtificialDelay(scenario);

        String specific = "%s/%s/%s.%s.json".formatted(basePath, domain, operation, scenario.fileSuffix());
        JsonNode body = readTree(specific).orElse(null);
        if (body != null) {
            log.debug("Scenario {} resolved via {}", scenario.headerValue(), specific);
            throw new MockScenarioException(scenario, body);
        }

        String generic = "%s/_scenarios/%s.json".formatted(basePath, scenario.fileSuffix());
        body = readTree(generic).orElse(null);
        if (body != null) {
            log.debug("Scenario {} resolved via generic {}", scenario.headerValue(), generic);
            throw new MockScenarioException(scenario, body);
        }

        log.debug("Scenario {} has no JSON body; synthesising error response", scenario.headerValue());
        throw new MockScenarioException(scenario);
    }

    /** Convenience: resolve + bind to type. */
    public <T> T resolve(String domain, String operation, Class<T> type) {
        return objectMapper.convertValue(resolve(domain, operation), type);
    }

    /** Convenience: resolve + bind to TypeReference (for parameterised types). */
    public <T> T resolve(String domain, String operation, TypeReference<T> typeRef) {
        return objectMapper.convertValue(resolve(domain, operation), typeRef);
    }

    /**
     * Resolve a single item by id from a list mock file. Useful for "get by id"
     * endpoints — returns the first element whose {@code id} field equals
     * {@code resourceId}, or throws {@link MockResourceNotFoundException}.
     *
     * <p>Honours the active scenario via {@link #resolve(String, String)}.</p>
     */
    public JsonNode resolveById(String domain, String operation, String resourceType, String resourceId) {
        JsonNode collection = resolve(domain, operation);
        if (collection != null && collection.isArray()) {
            for (JsonNode node : collection) {
                JsonNode idNode = node.get("id");
                if (idNode != null && resourceId.equals(idNode.asText())) {
                    return node;
                }
            }
        } else if (collection != null && collection.has("id") && resourceId.equals(collection.get("id").asText())) {
            return collection;
        }
        throw new MockResourceNotFoundException(resourceType, resourceId);
    }

    /** Read raw JSON tree at {@code classpath:&lt;path&gt;}, with optional caching. */
    private java.util.Optional<JsonNode> readTree(String path) {
        if (cacheEnabled && cache.containsKey(path)) {
            cacheHits.incrementAndGet();
            return java.util.Optional.of(cache.get(path));
        }
        Resource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            return java.util.Optional.empty();
        }
        try (InputStream in = resource.getInputStream()) {
            JsonNode tree = objectMapper.readTree(in);
            if (cacheEnabled) {
                cache.put(path, tree);
            }
            cacheMisses.incrementAndGet();
            return java.util.Optional.of(tree);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read mock JSON: " + path, ex);
        }
    }

    private void applyArtificialDelay(MockScenario scenario) {
        if (scenario == MockScenario.TIMEOUT && timeoutDelayMs > 0) {
            try {
                Thread.sleep(timeoutDelayMs);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static String trimSlashes(String path) {
        String result = path == null ? "mocks" : path;
        while (result.startsWith("/")) result = result.substring(1);
        while (result.endsWith("/")) result = result.substring(0, result.length() - 1);
        return result;
    }
}
