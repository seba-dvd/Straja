package com.straja.monitor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base class for integration tests: one MySQL container shared by all test classes (singleton pattern),
 * full application context, MockMvc with mocked JWTs (no Keycloak needed).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    static {
        MYSQL.start();
    }

    @Autowired
    protected MockMvc mvc;

    protected static JwtRequestPostProcessor user(String username, String... roles) {
        GrantedAuthority[] authorities = Arrays.stream(roles)
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .toArray(GrantedAuthority[]::new);
        return jwt().jwt(token -> token.claim("preferred_username", username)).authorities(authorities);
    }

    protected static JwtRequestPostProcessor analyst() {
        return user("analyst", "ANALYST", "VIEWER");
    }

    protected static JwtRequestPostProcessor viewer() {
        return user("viewer", "VIEWER");
    }

    protected static JwtRequestPostProcessor admin() {
        return user("admin", "ADMIN", "ANALYST", "VIEWER");
    }
}
