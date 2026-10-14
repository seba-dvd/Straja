package com.straja.common.security;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;

/** Builds the token validator used by every service: timestamps, issuer and audience. */
public final class StrajaJwtValidators {

    private StrajaJwtValidators() {
    }

    public static OAuth2TokenValidator<Jwt> create(StrajaSecurityProperties properties) {
        return new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuerUri()),
                new AudienceValidator(properties.audience()));
    }
}
