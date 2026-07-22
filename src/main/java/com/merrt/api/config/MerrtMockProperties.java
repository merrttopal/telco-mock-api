package com.merrt.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.util.List;

/**
 * Strongly-typed configuration root for the merrt sandbox, bound from the
 * {@code merrt.*} section of {@code application.yml}.
 */
@ConfigurationProperties(prefix = "merrt")
public record MerrtMockProperties(
        @NestedConfigurationProperty Api api,
        @NestedConfigurationProperty Mock mock,
        @NestedConfigurationProperty Security security
) {

    public record Api(
            String baseDomain,
            String title,
            String description,
            String contactEmail,
            String contactUrl,
            String version
    ) {}

    public record Mock(
            String basePath,
            boolean cacheEnabled,
            long timeoutDelayMs,
            String scenarioHeader,
            String requestIdHeader
    ) {}

    public record Security(
            @NestedConfigurationProperty Jwt jwt,
            List<Client> clients,
            @NestedConfigurationProperty RateLimit rateLimit,
            List<String> permitAllPaths
    ) {
        public record Jwt(
                String secret,
                String issuer,
                String audience,
                long expirationMinutes
        ) {}

        public record Client(
                String id,
                String secret,
                List<String> roles
        ) {}

        public record RateLimit(
                boolean enabled,
                int requestsPerMinute,
                List<String> headerSourcePriority,
                List<String> whitelist
        ) {}
    }
}
