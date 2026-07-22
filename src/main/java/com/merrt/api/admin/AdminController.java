package com.merrt.api.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.merrt.api.common.mock.JsonMockProvider;
import com.merrt.api.common.model.ResponseModel;
import com.merrt.api.config.MerrtMockProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Engine introspection and diagnostic surface — NOT a TMF API.
 *
 * <p>Mounted under {@code /_meta/admin/*}. Useful for home-server operators who
 * want to inspect the cache, hot-reload templates without restart, or check
 * JVM/process health.</p>
 */
@RestController
@RequestMapping(
        path = "/_meta/admin",
        produces = MediaType.APPLICATION_JSON_VALUE
)
@Tag(name = "Engine Admin", description = "Diagnostics, cache control, template introspection (non-TMF)")
@io.swagger.v3.oas.annotations.Hidden
public class AdminController {

    private final JsonMockProvider provider;
    private final MerrtMockProperties properties;
    private final ObjectMapper objectMapper;
    private final BuildProperties buildProperties;
    private final OffsetDateTime startedAt = OffsetDateTime.now();

    public AdminController(JsonMockProvider provider,
                           MerrtMockProperties properties,
                           ObjectMapper objectMapper,
                           org.springframework.beans.factory.ObjectProvider<BuildProperties> buildPropertiesProvider) {
        this.provider = provider;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.buildProperties = buildPropertiesProvider.getIfAvailable();
    }

    @GetMapping("/health")
    @Operation(
            summary = "Liveness + readiness probe",
            description = """
                    **Business Use Case**: Replaces the need for Spring Boot Actuator in this
                    deployment. Returns `UP` once the mock corpus is loadable.

                    **Dynamic Behavior**: Performs a synthetic read of the success-error fallback
                    template; if Spring is up and resources are reachable, returns 200 / `UP`.
                    """
    )
    public ResponseModel<Map<String, Object>> health() {
        Map<String, Object> out = new LinkedHashMap<>();
        boolean classpathReachable;
        try {
            new org.springframework.core.io.ClassPathResource(
                    properties.mock().basePath() + "/_scenarios/server-error.json")
                    .getInputStream().close();
            classpathReachable = true;
        } catch (IOException ignored) {
            classpathReachable = false;
        }
        out.put("status", classpathReachable ? "UP" : "DEGRADED");
        out.put("classpathReachable", classpathReachable);
        out.put("startedAt", startedAt);
        out.put("upSince", Duration.between(startedAt, OffsetDateTime.now()).toSeconds() + "s");
        return ResponseModel.success(out);
    }

    @GetMapping("/build")
    @Operation(
            summary = "Build / version information",
            description = """
                    **Business Use Case**: Confirms which artefact is running — useful when
                    multiple revisions are deployed across machines.

                    **Dynamic Behavior**: Reflects whatever was captured at build time via the
                    Spring Boot `build-info` goal (if enabled) plus the runtime JVM version.
                    """
    )
    public ResponseModel<Map<String, Object>> build() {
        Map<String, Object> out = new LinkedHashMap<>();
        if (buildProperties != null) {
            out.put("name", buildProperties.getName());
            out.put("version", buildProperties.getVersion());
            out.put("group", buildProperties.getGroup());
            out.put("artifact", buildProperties.getArtifact());
            out.put("buildTime", buildProperties.getTime());
        } else {
            out.put("name", "merrt-api-service");
            out.put("version", "dev");
        }
        out.put("javaVersion", System.getProperty("java.version"));
        out.put("javaVendor", System.getProperty("java.vendor"));
        out.put("osName", System.getProperty("os.name"));
        out.put("osArch", System.getProperty("os.arch"));
        out.put("startedAt", startedAt);
        return ResponseModel.success(out);
    }

    @GetMapping("/jvm")
    @Operation(
            summary = "JVM process diagnostics",
            description = """
                    **Business Use Case**: Quick view of memory pressure on the home server
                    without installing Actuator or Prometheus.

                    **Dynamic Behavior**: Returns current heap + non-heap usage from JMX. On
                    a GraalVM native image, native runtime stats are returned where available.
                    """
    )
    public ResponseModel<Map<String, Object>> jvm() {
        Map<String, Object> out = new LinkedHashMap<>();

        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        MemoryUsage nonHeap = ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage();
        out.put("heap", memoryMap(heap));
        out.put("nonHeap", memoryMap(nonHeap));

        Runtime runtime = Runtime.getRuntime();
        out.put("availableProcessors", runtime.availableProcessors());
        out.put("totalMemoryMB", runtime.totalMemory() / 1024 / 1024);
        out.put("freeMemoryMB", runtime.freeMemory() / 1024 / 1024);
        out.put("maxMemoryMB", runtime.maxMemory() / 1024 / 1024);
        out.put("uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        out.put("threadCount", ManagementFactory.getThreadMXBean().getThreadCount());

        return ResponseModel.success(out);
    }

    @GetMapping("/templates")
    @Operation(
            summary = "List all mock JSON templates discoverable on the classpath",
            description = """
                    **Business Use Case**: Verify exactly which templates are deployed — useful
                    when debugging a 404 caused by a missing scenario file.

                    **Dynamic Behavior**: Scans the classpath for {@code mocks/**/*.json},
                    sorts the results, and returns the list. The scan is bounded to the configured
                    `merrt.mock.base-path` root.
                    """
    )
    public ResponseModel<Map<String, Object>> templates() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("basePath", provider.getBasePath());

        List<String> templates = new ArrayList<>();
        try {
            org.springframework.core.io.support.PathMatchingResourcePatternResolver resolver =
                    new org.springframework.core.io.support.PathMatchingResourcePatternResolver();
            org.springframework.core.io.Resource[] resources =
                    resolver.getResources("classpath:" + provider.getBasePath() + "/**/*.json");
            for (org.springframework.core.io.Resource resource : resources) {
                String url = resource.getURL().toString();
                int idx = url.indexOf(provider.getBasePath());
                if (idx >= 0) {
                    templates.add(url.substring(idx));
                } else {
                    templates.add(resource.getFilename());
                }
            }
        } catch (IOException ex) {
            out.put("error", ex.getMessage());
        }

        templates.sort(String::compareTo);
        out.put("count", templates.size());
        out.put("templates", templates);
        return ResponseModel.success(out);
    }

    @GetMapping("/cache")
    @Operation(
            summary = "Mock JSON cache statistics",
            description = """
                    **Business Use Case**: Confirm that templates are being served from memory
                    (not re-read from disk on every request).

                    **Dynamic Behavior**: Returns the current cache size, cumulative hit/miss
                    counters since startup, the configured base path and the cached key set.
                    """
    )
    public ResponseModel<Map<String, Object>> cache() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", properties.mock().cacheEnabled());
        out.put("basePath", provider.getBasePath());
        out.put("size", provider.getCacheSize());
        out.put("hits", provider.getCacheHits());
        out.put("misses", provider.getCacheMisses());
        out.put("keys", new TreeSet<>(provider.cachedKeys()));
        return ResponseModel.success(out);
    }

    @PostMapping("/cache/clear")
    @Operation(
            summary = "Clear the mock JSON cache",
            description = """
                    **Business Use Case**: After redeploying templates (when running outside the
                    JAR, e.g. via a mounted volume), force the engine to re-read on next request.

                    **Dynamic Behavior**: Drops every entry from the in-memory cache and resets
                    the hit/miss counters. Returns the number of entries that were evicted.
                    """
    )
    public ResponseModel<Map<String, Object>> clearCache() {
        int evicted = provider.clearCache();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("evicted", evicted);
        out.put("clearedAt", OffsetDateTime.now());
        return ResponseModel.success(out);
    }

    @GetMapping("/config")
    @Operation(
            summary = "Effective engine configuration",
            description = """
                    **Business Use Case**: Verify the runtime configuration as bound from
                    {@code application.yml} / environment variables.

                    **Dynamic Behavior**: Returns the bound `MerrtMockProperties` record values.
                    Secrets are not present in this configuration namespace.
                    """
    )
    public ResponseModel<Map<String, Object>> config() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("api", objectMapper.convertValue(properties.api(), Map.class));
        out.put("mock", objectMapper.convertValue(properties.mock(), Map.class));
        return ResponseModel.success(out);
    }


    private static Map<String, Object> memoryMap(MemoryUsage usage) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("initMB", usage.getInit() / 1024 / 1024);
        out.put("usedMB", usage.getUsed() / 1024 / 1024);
        out.put("committedMB", usage.getCommitted() / 1024 / 1024);
        out.put("maxMB", usage.getMax() < 0 ? -1 : usage.getMax() / 1024 / 1024);
        return out;
    }
}
