package com.straja.common.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * JWT validation settings shared by every Straja service.
 *
 * @param issuerUri expected {@code iss} claim: the public Keycloak realm URL (e.g. {@code http://localhost:5173/auth/realms/straja})
 * @param jwkSetUri where to fetch signing keys: the Keycloak URL reachable on the Docker network
 * @param audience  expected value in the {@code aud} claim
 */
@Validated
@ConfigurationProperties("straja.security")
public record StrajaSecurityProperties(
        @NotBlank String issuerUri,
        @NotBlank String jwkSetUri,
        @NotBlank String audience) {
}
