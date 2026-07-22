package com.merrt.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.merrt.api.common.model.ErrorModel;
import com.merrt.api.common.web.MockScenarioContext;
import com.merrt.api.config.MerrtMockProperties;
import com.merrt.api.security.jwt.JwtAuthenticationFilter;
import com.merrt.api.security.ratelimit.RateLimitFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.OffsetDateTime;
import java.util.List;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final RateLimitFilter rateLimitFilter;
    private final MerrtMockProperties properties;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtFilter,
                          RateLimitFilter rateLimitFilter,
                          MerrtMockProperties properties,
                          ObjectMapper objectMapper) {
        this.jwtFilter = jwtFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        List<String> publicPaths = properties.security().permitAllPaths() == null
                ? List.of()
                : properties.security().permitAllPaths();
        String[] publicArray = publicPaths.toArray(String[]::new);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authz -> authz
                        .requestMatchers(publicArray).permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/_meta/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) -> writeError(req, res,
                                HttpStatus.UNAUTHORIZED,
                                "MERRT-UNAUTHORIZED",
                                "Authentication required",
                                "Provide a Bearer token from /auth/token in the Authorization header."))
                        .accessDeniedHandler((req, res, e) -> writeError(req, res,
                                HttpStatus.FORBIDDEN,
                                "MERRT-FORBIDDEN",
                                "Insufficient role",
                                "Your token is valid but does not grant access to this endpoint."))
                )
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private void writeError(jakarta.servlet.http.HttpServletRequest request,
                            jakarta.servlet.http.HttpServletResponse response,
                            HttpStatus status,
                            String code,
                            String reason,
                            String message) throws java.io.IOException {
        ErrorModel body = ErrorModel.builder()
                .code(code)
                .reason(reason)
                .message(message)
                .status(String.valueOf(status.value()))
                .referenceError("https://api.merrt.com.tr/docs/auth")
                .timestamp(OffsetDateTime.now())
                .path(request.getRequestURI())
                .requestId(MockScenarioContext.requestId())
                .type("Error")
                .build();
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        if (status == HttpStatus.UNAUTHORIZED) {
            response.setHeader("WWW-Authenticate", "Bearer realm=\"merrt.com.tr\"");
        }
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
