package com.merrt.api.common.web;

import com.merrt.api.common.model.MockScenario;
import com.merrt.api.config.MerrtMockProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.UUID;

/**
 * Central interceptor that translates the {@code X-Mock-Scenario} HTTP header
 * into a {@link MockScenario} and publishes it on the {@link MockScenarioContext}
 * for the lifetime of the request.
 *
 * <p>Also seeds an {@code X-Request-Id} for correlation if the client did not
 * provide one, and echoes both headers back on the response.</p>
 */
@Component
public class MockScenarioInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(MockScenarioInterceptor.class);

    private final String scenarioHeader;
    private final String requestIdHeader;

    public MockScenarioInterceptor(MerrtMockProperties properties) {
        this.scenarioHeader = properties.mock().scenarioHeader();
        this.requestIdHeader = properties.mock().requestIdHeader();
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        MockScenario scenario = MockScenario.fromHeader(request.getHeader(scenarioHeader));
        MockScenarioContext.set(scenario);

        String requestId = request.getHeader(requestIdHeader);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        MockScenarioContext.setRequestId(requestId);

        response.setHeader(requestIdHeader, requestId);
        response.setHeader(scenarioHeader, scenario.headerValue());

        if (log.isDebugEnabled()) {
            log.debug("Incoming {} {} | scenario={} | requestId={}",
                    request.getMethod(), request.getRequestURI(), scenario.headerValue(), requestId);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        MockScenarioContext.clear();
    }
}
