package com.merrt.api.security.auth;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(name = "TokenRequest", description = "Client-credentials request for /auth/token")
public class TokenRequest {

    @NotBlank
    @JsonAlias({"client_id", "clientId", "username"})
    @Schema(example = "developer", description = "Configured sandbox client id. Accepts aliases: client_id, username.")
    private String clientId;

    @NotBlank
    @JsonAlias({"client_secret", "clientSecret", "password"})
    @Schema(example = "dev-sandbox-2026", description = "Configured client secret. Accepts aliases: client_secret, password.")
    private String clientSecret;

    @JsonAlias({"grant_type", "grantType"})
    @Schema(example = "client_credentials", description = "Optional grant type; always treated as client_credentials.")
    private String grantType;
}
