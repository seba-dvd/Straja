package com.straja.incident;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.util.Arrays;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Base class for integration tests: one MySQL container and one WireMock server (standing in for the
 * Telegram API) shared by all test classes, full application context, MockMvc with mocked JWTs.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    protected static final String TELEGRAM_TOKEN = "it-test-token";
    protected static final String TELEGRAM_PATH = "/bot" + TELEGRAM_TOKEN + "/sendMessage";

    protected static final String TOKEN_PATH = "/realms/straja/protocol/openid-connect/token";

    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    protected static final WireMockServer TELEGRAM = new WireMockServer(wireMockConfig().dynamicPort());

    static {
        MYSQL.start();
        TELEGRAM.start();
    }

    @DynamicPropertySource
    static void alertProperties(DynamicPropertyRegistry registry) {
        registry.add("straja.alerts.telegram.base-url", TELEGRAM::baseUrl);
        registry.add("straja.alerts.telegram.bot-token", () -> TELEGRAM_TOKEN);
        registry.add("straja.alerts.telegram.chat-id", () -> "-100200300");
        registry.add("straja.alerts.retry.backoff", () -> "10ms");
        registry.add("straja.attacks.ingest-enabled", () -> true);
        registry.add("straja.attacks.enrichment.enabled", () -> true);
        // Lookups run only when a test asks for them. WireMock plays Keycloak and intel-service too.
        registry.add("straja.attacks.enrichment.interval", () -> "1h");
        registry.add("straja.attacks.enrichment.intel-service-url", TELEGRAM::baseUrl);
        registry.add("spring.security.oauth2.client.provider.keycloak.token-uri", () -> TELEGRAM.baseUrl() + TOKEN_PATH);
        registry.add("spring.security.oauth2.client.registration.intel-service.client-secret", () -> "it-secret");
    }

    @Autowired
    protected MockMvc mvc;

    @BeforeEach
    void resetTelegram() {
        TELEGRAM.resetAll();
        TELEGRAM.stubFor(post(urlEqualTo(TELEGRAM_PATH)).willReturn(aResponse().withStatus(200).withBody("{\"ok\":true}")));
    }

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

    /** A client-credentials token of monitor-service with the machine permission. */
    protected static JwtRequestPostProcessor monitorService() {
        return jwt().jwt(token -> token
                        .claim("preferred_username", "service-account-monitor-service")
                        .claim("azp", "monitor-service"))
                .authorities(new SimpleGrantedAuthority("PERM_incident.signals"));
    }
}
