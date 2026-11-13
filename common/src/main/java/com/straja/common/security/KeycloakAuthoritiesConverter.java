package com.straja.common.security;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Maps a Keycloak access token to Spring authorities:
 * <ul>
 *   <li>realm roles ({@code realm_access.roles}) become {@code ROLE_<role>} (human users: ADMIN, ANALYST, VIEWER),</li>
 *   <li>client roles of the API client ({@code resource_access.<api-client>.roles}) become {@code PERM_<role>}
 *       (machine permissions such as {@code PERM_incident.signals}, see ADR 0004),</li>
 *   <li>OAuth2 scopes ({@code scope}) become {@code SCOPE_<scope>}.</li>
 * </ul>
 */
public final class KeycloakAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    static final String REALM_ACCESS_CLAIM = "realm_access";
    static final String RESOURCE_ACCESS_CLAIM = "resource_access";
    static final String ROLES_KEY = "roles";
    static final String SCOPE_CLAIM = "scope";

    private final String apiClientId;

    public KeycloakAuthoritiesConverter(String apiClientId) {
        this.apiClientId = apiClientId;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        roles(jwt.getClaimAsMap(REALM_ACCESS_CLAIM))
                .forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
        roles(apiClientAccess(jwt))
                .forEach(role -> authorities.add(new SimpleGrantedAuthority("PERM_" + role)));
        scopes(jwt).forEach(scope -> authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope)));
        return authorities;
    }

    private Map<?, ?> apiClientAccess(Jwt jwt) {
        Map<String, Object> resourceAccess = jwt.getClaimAsMap(RESOURCE_ACCESS_CLAIM);
        if (resourceAccess != null && resourceAccess.get(apiClientId) instanceof Map<?, ?> clientAccess) {
            return clientAccess;
        }
        return null;
    }

    private static List<String> roles(Map<?, ?> access) {
        if (access == null || !(access.get(ROLES_KEY) instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream().filter(String.class::isInstance).map(String.class::cast).toList();
    }

    private static List<String> scopes(Jwt jwt) {
        String scope = jwt.getClaimAsString(SCOPE_CLAIM);
        if (scope == null || scope.isBlank()) {
            return List.of();
        }
        return List.of(scope.trim().split("\\s+"));
    }
}
