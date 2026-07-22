package com.merrt.api.security.auth;

import com.merrt.api.config.MerrtMockProperties;
import com.merrt.api.security.jwt.JwtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping(path = "/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Authentication", description = """
        Issue Bearer tokens for the sandbox.
        
        **Built-in demo clients** (override any of these via environment variables shown in parentheses):
        
        | clientId    | clientSecret              | roles        | env override          |
        |-------------|---------------------------|--------------|------------------------|
        | `developer` | `dev-sandbox-2026`        | USER         | `MERRT_DEV_SECRET`     |
        | `demo`      | `demo`                    | USER         | `MERRT_DEMO_SECRET`    |
        
        Tokens are signed HS256 JWTs valid for 60 minutes.
        """)
@SecurityRequirements
public class AuthController {

    private final JwtService jwtService;
    private final List<MerrtMockProperties.Security.Client> clients;

    public AuthController(JwtService jwtService, MerrtMockProperties properties) {
        this.jwtService = jwtService;
        this.clients = properties.security().clients() == null
                ? List.of()
                : properties.security().clients();
    }

    @PostMapping(value = "/token", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Exchange client credentials for an access token",
            description = """
                    Submit a `clientId` + `clientSecret` pair; receive a signed JWT.
                    
                    **Try-it-out tips**: pick one of the example payloads from the dropdown
                    below — `developer` or `demo`.
                    
                    **Reuse the token**: copy the `access_token` from the response, click
                    **Authorize** in the top-right of this Swagger UI, paste it into the
                    `BearerAuth` field (no `Bearer ` prefix needed), then any endpoint
                    becomes try-it-out enabled.
                    """,
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Pick one of the example credentials to try the flow.",
                    required = true,
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = TokenRequest.class),
                            examples = {
                                    @ExampleObject(
                                            name = "developer (USER)",
                                            summary = "Default USER role — recommended for trying TMF endpoints",
                                            value = """
                                                    {
                                                      "clientId": "developer",
                                                      "clientSecret": "dev-sandbox-2026"
                                                    }
                                                    """),
                                    @ExampleObject(
                                            name = "demo (USER)",
                                            summary = "Simplest credentials for live demos",
                                            value = """
                                                    {
                                                      "clientId": "demo",
                                                      "clientSecret": "demo"
                                                    }
                                                    """),

                                    @ExampleObject(
                                            name = "OAuth2 alias style",
                                            summary = "Field aliases (client_id / client_secret) are also accepted",
                                            value = """
                                                    {
                                                      "client_id": "developer",
                                                      "client_secret": "dev-sandbox-2026",
                                                      "grant_type": "client_credentials"
                                                    }
                                                    """)
                            }))
    )
    public ResponseEntity<Map<String, Object>> issueToken(@Valid @RequestBody TokenRequest request) {
        MerrtMockProperties.Security.Client matched = clients.stream()
                .filter(c -> Objects.equals(c.id(), request.getClientId()))
                .filter(c -> Objects.equals(c.secret(), request.getClientSecret()))
                .findFirst()
                .orElseThrow(() -> new BadCredentialsException(
                        "Unknown clientId or invalid clientSecret"));

        JwtService.IssuedToken token = jwtService.issue(matched.id(), matched.roles());
        return ResponseEntity.ok(token.toResponseBody());
    }
}
