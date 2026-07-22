package com.merrt.api.common.web;

import com.merrt.api.common.model.MockScenario;

/**
 * ThreadLocal holder for the currently active {@link MockScenario}.
 *
 * <p>Populated by {@code MockScenarioInterceptor} on every incoming request and
 * cleared in {@code afterCompletion}. Services and providers can call
 * {@link #current()} to retrieve the scenario without having to inject
 * {@link jakarta.servlet.http.HttpServletRequest}.</p>
 *
 * <p>ThreadLocal is preferred over a {@code @RequestScope} bean for native-image
 * compatibility — no CGLIB proxy required.</p>
 */
public final class MockScenarioContext {

    private static final ThreadLocal<MockScenario> CURRENT =
            ThreadLocal.withInitial(() -> MockScenario.SUCCESS);

    private static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();

    private MockScenarioContext() {
    }

    public static void set(MockScenario scenario) {
        CURRENT.set(scenario == null ? MockScenario.SUCCESS : scenario);
    }

    public static MockScenario current() {
        return CURRENT.get();
    }

    public static void setRequestId(String requestId) {
        REQUEST_ID.set(requestId);
    }

    public static String requestId() {
        return REQUEST_ID.get();
    }

    public static void clear() {
        CURRENT.remove();
        REQUEST_ID.remove();
    }
}
