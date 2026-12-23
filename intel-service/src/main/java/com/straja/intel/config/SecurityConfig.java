package com.straja.intel.config;

import com.straja.common.security.StrajaHttpSecurity;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter jwtAuthenticationConverter)
            throws Exception {
        // TODO(phase2): open /internal/intel/** to incident-service when it enriches honeypot events.
        return StrajaHttpSecurity.applyDefaults(http, jwtAuthenticationConverter,
                auth -> auth.requestMatchers("/internal/**").denyAll()).build();
    }
}
