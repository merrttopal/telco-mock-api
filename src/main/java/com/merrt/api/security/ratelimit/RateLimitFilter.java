package com.merrt.api.security.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.merrt.api.common.model.ErrorModel;
import com.merrt.api.common.web.MockScenarioContext;
import com.merrt.api.config.MerrtMockProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * IP-based rate limiter enforced before any controller logic runs.
 *
 * <p>Each remote address is granted a token bucket sized to
 * {@code merrt.security.rate-limit.requests-per-minute} tokens that refill
 * at the same rate over a rolling 60-second window. Clients that exhaust
 * their bucket receive a TMF-shaped {@code 429 Too Many Requests} response
 * with the standard {@code Retry-After} header.</p>
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final boolean enabled;
    private final int requestsPerMinute;
    private final List<String> headerPriority;
    private final Set<String> whitelist;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;
    private final List<String> excludedPaths;

    public RateLimitFilter(MerrtMockProperties properties, ObjectMapper objectMapper) {
        MerrtMockProperties.Security.RateLimit cfg = properties.security().rateLimit();
        this.enabled = cfg.enabled();
        this.requestsPerMinute = cfg.requestsPerMinute();
        this.headerPriority = cfg.headerSourcePriority() == null ? List.of() : cfg.headerSourcePriority();
        this.whitelist = cfg.whitelist() == null ? Set.of() : Set.copyOf(cfg.whitelist());
        this.objectMapper = objectMapper;
        this.excludedPaths = List.of(
                "/v3/api-docs/**",
                "/swagger-ui/**",
                "/swagger-ui.html",
                "/favicon.ico"
        );
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) return true;
        String path = request.getRequestURI();
        return excludedPaths.stream().anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String clientKey = resolveClientKey(request);
        if (whitelist.contains(clientKey)) {
            chain.doFilter(request, response);
            return;
        }

        Bucket bucket = buckets.computeIfAbsent(clientKey, key -> newBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        response.setHeader("X-RateLimit-Limit", String.valueOf(requestsPerMinute));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(probe.getRemainingTokens(), 0)));

        if (probe.isConsumed()) {
            chain.doFilter(request, response);
            return;
        }

        long retryAfterSeconds = Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
        log.warn("Rate limit exceeded for client {}, retry in {}s", clientKey, retryAfterSeconds);
        writeTooManyRequests(request, response, clientKey, retryAfterSeconds);
    }

    private Bucket newBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(requestsPerMinute)
                        .refillIntervally(requestsPerMinute, Duration.ofMinutes(1))
                        .build())
                .build();
    }

    private String resolveClientKey(HttpServletRequest request) {
        for (String header : headerPriority) {
            String value = request.getHeader(header);
            if (value != null && !value.isBlank()) {
                int comma = value.indexOf(',');
                return (comma > 0 ? value.substring(0, comma) : value).trim();
            }
        }
        return request.getRemoteAddr();
    }

    private void writeTooManyRequests(HttpServletRequest request,
                                      HttpServletResponse response,
                                      String clientKey,
                                      long retryAfterSeconds) throws IOException {
        ErrorModel body = ErrorModel.builder()
                .code("MERRT-RATE-LIMIT")
                .reason("Too many requests")
                .message("Fair use policy: " + requestsPerMinute
                        + " requests per minute per client. Retry in " + retryAfterSeconds + " seconds.")
                .status("429")
                .referenceError("https://api.merrt.com.tr/docs/fair-use")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setHeader("X-RateLimit-Client", clientKey);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
