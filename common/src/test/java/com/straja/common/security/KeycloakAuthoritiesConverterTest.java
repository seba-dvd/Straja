package com.straja.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakAuthoritiesConverterTest {

    private final KeycloakAuthoritiesConverter converter = new KeycloakAuthoritiesConverter();

    @Test
    void mapsRealmRolesAndScopes() {
        Jwt jwt = jwt(Map.of(
                "realm_access", Map.of("roles", List.of("ANALYST", "VIEWER")),
                "scope", "openid profile incident.signals"));

        assertThat(converter.convert(jwt)).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_ANALYST", "ROLE_VIEWER",
                        "SCOPE_openid", "SCOPE_profile", "SCOPE_incident.signals");
    }

    @Test
    void toleratesMissingClaims() {
        assertThat(converter.convert(jwt(Map.of("sub", "x")))).isEmpty();
    }

    @Test
    void ignoresMalformedRolesClaim() {
        Jwt jwt = jwt(Map.of("realm_access", Map.of("roles", "ADMIN")));

        assertThat(converter.convert(jwt)).isEmpty();
    }

    static Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "RS256")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        claims.forEach(builder::claim);
        if (!claims.containsKey("sub")) {
            builder.subject("subject");
        }
        return builder.build();
    }
}
