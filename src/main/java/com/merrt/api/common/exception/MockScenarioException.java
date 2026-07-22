package com.merrt.api.common.exception;

import com.fasterxml.jackson.databind.JsonNode;
import com.merrt.api.common.model.MockScenario;

/**
 * Raised by the mock provider when the active {@link MockScenario} should
 * short-circuit the response with a simulated failure.
 *
 * <p>Optionally carries a domain-specific JSON body that overrides the generic
 * error body emitted by {@code GlobalExceptionHandler}.</p>
 */
public class MockScenarioException extends RuntimeException {

    private final MockScenario scenario;
    private final transient JsonNode body;

    public MockScenarioException(MockScenario scenario) {
        this(scenario, null);
    }

    public MockScenarioException(MockScenario scenario, JsonNode body) {
        super("Mock scenario triggered: " + scenario.headerValue());
        this.scenario = scenario;
        this.body = body;
    }

    public MockScenario getScenario() {
        return scenario;
    }

    public JsonNode getBody() {
        return body;
    }

    public boolean hasBody() {
        return body != null;
    }
}
