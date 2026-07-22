package com.merrt.api.common.web;

import com.merrt.api.common.model.MockScenario;
import com.merrt.api.common.model.ResponseModel;
import com.merrt.api.config.MerrtMockProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Engine-level diagnostic endpoints. These are NOT TMF endpoints; they belong
 * to the engine's control plane and are exposed under {@code /_meta/*}.
 *
 * <p>Provided in Step 1 so the wiring (interceptor + scenario context +
 * properties binding) can be smoke-tested before the TMF domains exist.</p>
 */
@RestController
@RequestMapping("/_meta")
@Tag(name = "Engine Meta", description = "merrt.com.tr mock engine introspection & diagnostics")
public class MetaController {

    private final MerrtMockProperties properties;

    public MetaController(MerrtMockProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/info")
    @Operation(summary = "Engine metadata",
            description = "Returns the public banner of the mock engine: base domain, version, title.")
    public ResponseModel<Map<String, Object>> info() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("title", properties.api().title());
        info.put("baseDomain", properties.api().baseDomain());
        info.put("version", properties.api().version());
        info.put("description", properties.api().description());
        info.put("scenarioHeader", properties.mock().scenarioHeader());
        info.put("requestIdHeader", properties.mock().requestIdHeader());
        return ResponseModel.success(info);
    }

    @GetMapping("/scenarios")
    @Operation(summary = "Available mock scenarios",
            description = "Lists every value accepted by the X-Mock-Scenario header together with the HTTP status it maps to.")
    public ResponseModel<Map<String, Object>> scenarios() {
        Map<String, Object> map = new LinkedHashMap<>();
        for (MockScenario s : MockScenario.values()) {
            map.put(s.headerValue(), Map.of(
                    "enum", s.name(),
                    "httpStatus", s.httpStatus().value(),
                    "failure", s.isFailure()
            ));
        }
        return ResponseModel.success(map);
    }

    @GetMapping("/echo-scenario")
    @Operation(summary = "Echo active scenario",
            description = "Returns the scenario currently selected via the X-Mock-Scenario header. "
                    + "Useful for verifying interceptor wiring.")
    public ResponseModel<Map<String, Object>> echoScenario(
            @RequestHeader(name = "X-Mock-Scenario", required = false) String mockScenarioHeader) {
        MockScenario scenario = MockScenarioContext.current();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scenario", scenario.headerValue());
        payload.put("enum", scenario.name());
        payload.put("httpStatus", scenario.httpStatus().value());
        payload.put("failure", scenario.isFailure());
        payload.put("requestId", MockScenarioContext.requestId());
        payload.put("rawHeader", mockScenarioHeader);
        return ResponseModel.success(payload);
    }
}
