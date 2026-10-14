package com.straja.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Resolves "who did this" for audit records.
 * Users resolve to their username, machine clients (Keycloak service accounts) to {@code client:<client-id>}.
 */
public final class ActorResolver {

    static final String SERVICE_ACCOUNT_PREFIX = "service-account-";
    public static final String UNKNOWN = "unknown";

    private ActorResolver() {
    }

    public static String currentActor() {
        return actorOf(SecurityContextHolder.getContext().getAuthentication());
    }

    public static String actorOf(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            return actorOf(jwtAuth.getToken());
        }
        return authentication != null && authentication.getName() != null ? authentication.getName() : UNKNOWN;
    }

    public static String actorOf(Jwt jwt) {
        String username = jwt.getClaimAsString("preferred_username");
        String clientId = jwt.getClaimAsString("azp");
        if (username != null && username.startsWith(SERVICE_ACCOUNT_PREFIX) && clientId != null) {
            return "client:" + clientId;
        }
        if (username != null && !username.isBlank()) {
            return username;
        }
        return jwt.getSubject() != null ? jwt.getSubject() : UNKNOWN;
    }
}
