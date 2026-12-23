package com.straja.intel.config;

import com.straja.common.security.StrajaHttpSecurity;
import com.straja.intel.api.InternalIntelController;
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
        // Closed at the URL level too, not only by @PreAuthorize on the controller.
        return StrajaHttpSecurity.applyDefaults(http, jwtAuthenticationConverter, auth -> auth
                .requestMatchers("/internal/intel/**").hasAuthority(InternalIntelController.LOOKUP_PERMISSION)
                .requestMatchers("/internal/**").denyAll()).build();
    }
}
