package com.straja.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

class StrajaJwtValidatorsTest {

    private static final String ISSUER = "http://localhost:5173/auth/realms/straja";

    private final OAuth2TokenValidator<Jwt> validator = StrajaJwtValidators.create(
            new StrajaSecurityProperties(ISSUER, "http://keycloak:8080/realms/straja/protocol/openid-connect/certs", "straja-api"));

    @Test
    void acceptsTokenWithExpectedIssuerAndAudience() {
        assertThat(validator.validate(token(ISSUER, List.of("account", "straja-api"), 60)).hasErrors()).isFalse();
    }

    @Test
    void rejectsWrongAudience() {
        assertThat(validator.validate(token(ISSUER, List.of("account"), 60)).hasErrors()).isTrue();
    }

    @Test
    void rejectsWrongIssuer() {
        assertThat(validator.validate(token("http://evil.example/realms/straja", List.of("straja-api"), 60)).hasErrors())
                .isTrue();
    }

    @Test
    void rejectsExpiredToken() {
        assertThat(validator.validate(token(ISSUER, List.of("straja-api"), -600)).hasErrors()).isTrue();
    }

    private static Jwt token(String issuer, List<String> audience, long expiresInSeconds) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("token").header("alg", "RS256")
                .issuer(issuer).audience(audience).subject("user")
                .issuedAt(now.minusSeconds(Math.max(0, -expiresInSeconds) + 1))
                .expiresAt(now.plusSeconds(expiresInSeconds))
                .build();
    }
}
