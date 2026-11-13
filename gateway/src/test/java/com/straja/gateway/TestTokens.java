package com.straja.gateway;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/** Signs Keycloak-shaped access tokens with a throwaway RSA key generated for the test run. */
final class TestTokens {

    static final String ISSUER = "http://issuer.test/realms/straja";
    static final String AUDIENCE = "straja-api";

    private static final RSAKey KEY = generate("gateway-it-key");
    private static final RSAKey FOREIGN_KEY = generate("gateway-it-key");

    private TestTokens() {
    }

    /** The public key as served by Keycloak's certs endpoint. */
    static String jwks() {
        return new JWKSet(KEY.toPublicJWK()).toString();
    }

    static String token(String username, String... realmRoles) {
        return token(KEY, username, claims -> {
        }, realmRoles);
    }

    static String token(String username, Consumer<JWTClaimsSet.Builder> customizer, String... realmRoles) {
        return token(KEY, username, customizer, realmRoles);
    }

    /** Right key id and claims, but signed by a key the gateway does not trust. */
    static String forgedToken(String username, String... realmRoles) {
        return token(FOREIGN_KEY, username, claims -> {
        }, realmRoles);
    }

    private static String token(RSAKey key, String username, Consumer<JWTClaimsSet.Builder> customizer,
                                String... realmRoles) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject("id-of-" + username)
                .claim("preferred_username", username)
                .claim("azp", "straja-web")
                .claim("realm_access", Map.of("roles", List.of(realmRoles)))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)));
        customizer.accept(claims);
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                claims.build());
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private static RSAKey generate(String keyId) {
        try {
            return new RSAKeyGenerator(2048).keyID(keyId).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
