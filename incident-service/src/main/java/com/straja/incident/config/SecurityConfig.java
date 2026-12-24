package com.straja.incident.config;

import com.straja.common.security.StrajaHttpSecurity;
import com.straja.incident.api.InternalSignalController;
import com.straja.incident.attack.IngestController;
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
        // Internal endpoints are closed at the URL level too, not only by @PreAuthorize:
        // a future controller under /internal/** is protected even if its annotation is forgotten.
        return StrajaHttpSecurity.applyDefaults(http, jwtAuthenticationConverter, auth -> auth
                .requestMatchers("/internal/incidents/**").hasAuthority(InternalSignalController.SIGNALS_PERMISSION)
                .requestMatchers("/internal/**").denyAll()
                .requestMatchers("/api/ingest/**").hasAuthority(IngestController.INGEST_PERMISSION)).build();
    }
}
