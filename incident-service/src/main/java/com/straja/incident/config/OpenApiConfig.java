package com.straja.incident.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.OAuthScope;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(
        info = @Info(title = "Straja incident-service", version = "v1",
                description = "Incidents with dedup and lifecycle, audit log, alerts, attack events and detection rules. Reached through the gateway."),
        servers = @Server(url = "/", description = "Through the gateway"),
        security = {@SecurityRequirement(name = "keycloak"), @SecurityRequirement(name = "bearer-jwt")})
// Swagger UI "Authorize": log in at Keycloak (authorization code + PKCE), or paste an access token.
@SecurityScheme(name = "keycloak", type = SecuritySchemeType.OAUTH2,
        flows = @OAuthFlows(authorizationCode = @OAuthFlow(
                authorizationUrl = "${straja.security.issuer-uri}/protocol/openid-connect/auth",
                tokenUrl = "${straja.security.issuer-uri}/protocol/openid-connect/token",
                scopes = @OAuthScope(name = "openid", description = "OpenID Connect"))))
@SecurityScheme(name = "bearer-jwt", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
