package com.straja.common.security;

import static com.straja.common.security.KeycloakAuthoritiesConverterTest.jwt;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

class ActorResolverTest {

    @Test
    void userResolvesToUsername() {
        assertThat(ActorResolver.actorOf(jwt(Map.of("preferred_username", "analyst", "azp", "straja-web"))))
                .isEqualTo("analyst");
    }

    @Test
    void serviceAccountResolvesToClientId() {
        assertThat(ActorResolver.actorOf(jwt(Map.of(
                "preferred_username", "service-account-monitor-service", "azp", "monitor-service"))))
                .isEqualTo("client:monitor-service");
    }

    @Test
    void fallsBackToSubject() {
        assertThat(ActorResolver.actorOf(jwt(Map.of("sub", "abc-123")))).isEqualTo("abc-123");
    }

    @Test
    void nullAuthenticationIsUnknown() {
        assertThat(ActorResolver.actorOf((org.springframework.security.core.Authentication) null))
                .isEqualTo(ActorResolver.UNKNOWN);
    }
}
