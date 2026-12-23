package com.straja.gateway;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;

/**
 * The gateway on a real port, with real signed tokens (throwaway key, JWKS served by WireMock),
 * Redis in Testcontainers and one WireMock server standing in for all backend services.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayIT {

    private static final String JWKS_PATH = "/realms/straja/protocol/openid-connect/certs";

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    static final WireMockServer BACKEND = new WireMockServer(wireMockConfig().dynamicPort());

    static {
        REDIS.start();
        BACKEND.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("MONITOR_SERVICE_URL", BACKEND::baseUrl);
        registry.add("INCIDENT_SERVICE_URL", BACKEND::baseUrl);
        registry.add("INTEL_SERVICE_URL", BACKEND::baseUrl);
        registry.add("straja.security.issuer-uri", () -> TestTokens.ISSUER);
        registry.add("straja.security.jwk-set-uri", () -> BACKEND.baseUrl() + JWKS_PATH);
        registry.add("straja.gateway.rate-limit.replenish-rate", () -> 2);
        registry.add("straja.gateway.rate-limit.burst-capacity", () -> 6);
    }

    @Autowired
    WebTestClient client;

    @BeforeEach
    void stubBackends() {
        BACKEND.resetAll();
        BACKEND.stubFor(get(urlEqualTo(JWKS_PATH)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody(TestTokens.jwks())));
        BACKEND.stubFor(any(urlPathMatching("/api/.*")).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody("{\"from\":\"backend\"}")));
        BACKEND.stubFor(get(urlEqualTo("/v3/api-docs")).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody("{\"openapi\":\"3.1.0\"}")));
    }

    @Test
    void requestWithoutTokenIsUnauthorizedAndNeverReachesABackend() {
        client.get().uri("/api/assets").exchange().expectStatus().isUnauthorized();

        BACKEND.verify(0, anyRequestedFor(urlPathMatching("/api/.*")));
    }

    @Test
    void viewerReadsThroughEveryRouteAndTheTokenIsForwarded() {
        String token = TestTokens.token("viewer-routes", "VIEWER");

        for (String path : List.of("/api/assets?page=0", "/api/checks/5/results", "/api/incidents/7/events",
                "/api/intel/status")) {
            client.get().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.from").isEqualTo("backend");
        }
        BACKEND.verify(getRequestedFor(urlEqualTo("/api/assets?page=0"))
                .withHeader("Authorization", equalTo("Bearer " + token)));
    }

    @Test
    void rolesAreEnforcedPerHttpMethod() {
        String viewer = "Bearer " + TestTokens.token("viewer-roles", "VIEWER");
        String analyst = "Bearer " + TestTokens.token("analyst-roles", "ANALYST", "VIEWER");
        String admin = "Bearer " + TestTokens.token("admin-roles", "ADMIN", "ANALYST", "VIEWER");

        client.post().uri("/api/assets").header(HttpHeaders.AUTHORIZATION, viewer)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isForbidden();
        client.post().uri("/api/assets").header(HttpHeaders.AUTHORIZATION, analyst)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isOk();
        client.put().uri("/api/checks/1").header(HttpHeaders.AUTHORIZATION, analyst)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isOk();
        client.delete().uri("/api/assets/1").header(HttpHeaders.AUTHORIZATION, analyst)
                .exchange().expectStatus().isForbidden();
        client.delete().uri("/api/assets/1").header(HttpHeaders.AUTHORIZATION, admin)
                .exchange().expectStatus().isOk();
        client.get().uri("/api/assets").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + TestTokens.token("no-roles")).exchange().expectStatus().isForbidden();
    }

    @Test
    void theHoneypotCanSendEventsAndNothingElse() {
        String honeypot = "Bearer " + TestTokens.token("service-account-honeypot-shipper", claims -> claims
                .claim("resource_access", Map.of("straja-api", Map.of("roles", List.of("events.ingest")))));
        String admin = "Bearer " + TestTokens.token("admin-ingest", "ADMIN", "ANALYST", "VIEWER");

        client.post().uri("/api/ingest/events").header(HttpHeaders.AUTHORIZATION, honeypot)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isOk();
        client.post().uri("/api/ingest/events").header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isForbidden();
        client.get().uri("/api/ingest/events").header(HttpHeaders.AUTHORIZATION, admin)
                .exchange().expectStatus().isForbidden();
        for (String path : List.of("/api/attacks/status", "/api/incidents", "/api/assets")) {
            client.get().uri(path).header(HttpHeaders.AUTHORIZATION, honeypot)
                    .exchange().expectStatus().isForbidden();
        }
    }

    @Test
    void analystsMayRemovePracticeDataButNothingElse() {
        String analyst = "Bearer " + TestTokens.token("analyst-practice", "ANALYST", "VIEWER");

        client.delete().uri("/api/attacks/practice").header(HttpHeaders.AUTHORIZATION, analyst)
                .exchange().expectStatus().isOk();
        client.delete().uri("/api/attacks/other").header(HttpHeaders.AUTHORIZATION, analyst)
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void internalPathsAreNeverRouted() {
        String admin = "Bearer " + TestTokens.token("admin-internal", "ADMIN", "ANALYST", "VIEWER");

        client.post().uri("/internal/incidents/signals").header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isNotFound();
        client.get().uri("/internal").exchange().expectStatus().isNotFound();
        client.get().uri("/INTERNAL/anything").header(HttpHeaders.AUTHORIZATION, admin)
                .exchange().expectStatus().isNotFound();
        client.get().uri("/api/incidents/../../internal/incidents/signals")
                .header(HttpHeaders.AUTHORIZATION, admin).exchange()
                .expectStatus().value(status -> assertThat(status).isBetween(400, 499));

        assertThat(BACKEND.findAll(anyRequestedFor(anyUrl())).stream().map(request -> request.getUrl()))
                .noneMatch(url -> url.toLowerCase().contains("internal"));
    }

    @Test
    void unknownPathsAreDeniedEvenForAdmins() {
        String admin = "Bearer " + TestTokens.token("admin-unknown", "ADMIN", "ANALYST", "VIEWER");

        client.get().uri("/actuator/env").header(HttpHeaders.AUTHORIZATION, admin)
                .exchange().expectStatus().isForbidden();
        client.get().uri("/something-else").header(HttpHeaders.AUTHORIZATION, admin)
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void invalidTokensAreRejected() {
        List<String> badTokens = List.of(
                TestTokens.token("wrong-audience", claims -> claims.audience("account"), "ADMIN"),
                TestTokens.token("wrong-issuer", claims -> claims.issuer("http://evil.test/realms/straja"), "ADMIN"),
                TestTokens.token("expired", claims -> claims
                        .issueTime(Date.from(Instant.now().minusSeconds(900)))
                        .expirationTime(Date.from(Instant.now().minusSeconds(600))), "ADMIN"),
                TestTokens.forgedToken("forged", "ADMIN"),
                "not-a-jwt");

        for (String token : badTokens) {
            client.get().uri("/api/assets").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .exchange().expectStatus().isUnauthorized();
        }
        BACKEND.verify(0, anyRequestedFor(urlPathMatching("/api/.*")));
    }

    @Test
    void requestsBeyondTheBurstAreRateLimitedPerUser() {
        String flooder = "Bearer " + TestTokens.token("flooder", "VIEWER");
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            statuses.add(client.get().uri("/api/assets").header(HttpHeaders.AUTHORIZATION, flooder).exchange()
                    .returnResult(Void.class).getStatus().value());
        }

        assertThat(statuses.get(0)).isEqualTo(200);
        assertThat(statuses).contains(429);
        assertThat(statuses).allMatch(status -> status == 200 || status == 429);

        // Another user has their own bucket.
        client.get().uri("/api/assets").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + TestTokens.token("bystander", "VIEWER")).exchange().expectStatus().isOk();
    }

    @Test
    void apiDocsOfEachServiceAreProxiedWithoutAToken() {
        for (String service : List.of("monitor", "incident", "intel")) {
            client.get().uri("/v3/api-docs/" + service).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.openapi").isEqualTo("3.1.0");
        }
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }
}
