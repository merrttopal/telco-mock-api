package com.merrt.api.security.jwt;

import com.merrt.api.config.MerrtMockProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Issues and verifies HMAC-SHA256 JWTs for the sandbox.
 *
 * <p>Tokens carry the client subject, granted roles and an issuer/audience
 * pair so consumers can validate them with any standard JWT library.</p>
 */
@Service
public class JwtService {

    private final SecretKey signingKey;
    private final String issuer;
    private final String audience;
    private final long expirationMinutes;

    public JwtService(MerrtMockProperties properties) {
        MerrtMockProperties.Security.Jwt jwt = properties.security().jwt();
        byte[] secretBytes = jwt.secret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT secret must be at least 32 bytes (256 bits). Configured length: " + secretBytes.length);
        }
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.issuer = jwt.issuer();
        this.audience = jwt.audience();
        this.expirationMinutes = jwt.expirationMinutes();
    }

    public IssuedToken issue(String clientId, List<String> roles) {
        Instant now = Instant.now();
        Instant expiry = now.plus(expirationMinutes, ChronoUnit.MINUTES);
        String tokenId = UUID.randomUUID().toString();

        String token = Jwts.builder()
                .id(tokenId)
                .subject(clientId)
                .issuer(issuer)
                .audience().add(audience).and()
                .issuedAt(java.util.Date.from(now))
                .expiration(java.util.Date.from(expiry))
                .claim("roles", roles == null ? List.of() : roles)
                .claim("scope", "merrt:sandbox")
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        return new IssuedToken(token, clientId, expiry, expirationMinutes * 60, roles, tokenId);
    }

    public Claims parseAndValidate(String token) throws JwtException {
        Jws<Claims> jws = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .requireAudience(audience)
                .build()
                .parseSignedClaims(token);
        return jws.getPayload();
    }

    @SuppressWarnings("unchecked")
    public List<String> rolesFromClaims(Claims claims) {
        Object raw = claims.get("roles");
        if (raw instanceof List<?> list) {
            return (List<String>) list;
        }
        if (raw instanceof String s) {
            return List.of(s);
        }
        return List.of();
    }

    public long expirationMinutes() {
        return expirationMinutes;
    }

    public record IssuedToken(
            String accessToken,
            String subject,
            Instant expiresAt,
            long expiresInSeconds,
            List<String> roles,
            String tokenId
    ) {
        public Map<String, Object> toResponseBody() {
            return Map.of(
                    "access_token", accessToken,
                    "token_type", "Bearer",
                    "expires_in", expiresInSeconds,
                    "expires_at", expiresAt.toString(),
                    "subject", subject,
                    "roles", roles == null ? List.of() : roles,
                    "scope", "merrt:sandbox"
            );
        }
    }
}
