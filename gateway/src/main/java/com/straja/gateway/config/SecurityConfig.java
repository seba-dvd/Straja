package com.straja.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;

/**
 * First line of defense. Tokens are validated here (signature, issuer, audience, expiry) and coarse role
 * rules are applied per HTTP method; every service validates the token again and applies its own rules.
 * Anything that is not explicitly listed is denied.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
public class SecurityConfig {

    static final String[] PUBLIC_PATHS = {
            "/actuator/health", "/actuator/health/**",
            "/swagger-ui.html", "/swagger-ui/**", "/webjars/**", "/v3/api-docs", "/v3/api-docs/**"
    };

    private static final String API = "/api/**";

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http,
                                                  ReactiveJwtAuthenticationConverterAdapter jwtConverter) {
        return http
                // Stateless bearer-token API: no cookies, so CSRF protection does not apply.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers(HttpMethod.GET, PUBLIC_PATHS).permitAll()
                        // The honeypot has one permission and no role: it can send events and read nothing.
                        .pathMatchers(HttpMethod.POST, "/api/ingest/events").hasAuthority("PERM_events.ingest")
                        .pathMatchers("/api/ingest/**").denyAll()
                        .pathMatchers(HttpMethod.DELETE, "/api/attacks/practice").hasRole("ANALYST")
                        .pathMatchers(HttpMethod.GET, API).hasRole("VIEWER")
                        .pathMatchers(HttpMethod.POST, API).hasRole("ANALYST")
                        .pathMatchers(HttpMethod.PUT, API).hasRole("ANALYST")
                        .pathMatchers(HttpMethod.DELETE, API).hasRole("ADMIN")
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter)))
                .build();
    }
}
