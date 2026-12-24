package com.straja.monitor.signal;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.jayway.jsonpath.JsonPath;
import com.straja.monitor.IntegrationTest;
import com.straja.monitor.service.CheckScheduler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Check results to signals, through the real HTTP client: client-credentials token from a stubbed Keycloak,
 * then POST to a stubbed incident-service. Nothing here reaches the internet.
 */
class SignalReconcilerIT extends IntegrationTest {

    private static final String SIGNALS_PATH = "/internal/incidents/signals";

    @Autowired
    SignalReconciler reconciler;

    @Autowired
    CheckScheduler scheduler;

    @Autowired
    JdbcTemplate jdbc;

    private HttpServer target;
    private int port;

    @BeforeEach
    void setUp() throws IOException {
        startTarget(0);
        port = target.getAddress().getPort();

        jdbc.update("UPDATE checks SET enabled = FALSE");
        jdbc.update("DELETE FROM asset_signal_state");
        jdbc.update("DELETE FROM deleted_assets");

        REMOTE.resetAll();
        REMOTE.stubFor(WireMock.post(urlEqualTo(TOKEN_PATH)).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"access_token\":\"it-access-token\",\"token_type\":\"Bearer\",\"expires_in\":300}")));
        incidentServiceResponds(200);
    }

    @AfterEach
    void tearDown() {
        target.stop(0);
    }

    @Test
    void signalsDownOnceRepeatsAfterIntervalAndRecovers() throws Exception {
        long assetId = createAsset("HIGH");
        long checkId = createCheck(assetId, 2);

        runCheck(checkId);
        reconciler.reconcile();
        assertSignals(0);

        target.stop(0);
        runCheck(checkId);
        reconciler.reconcile();
        assertSignals(0); // one failure, the threshold is two

        runCheck(checkId);
        reconciler.reconcile();
        assertSignals(1);
        REMOTE.verify(postRequestedFor(urlEqualTo(SIGNALS_PATH))
                .withHeader("Authorization", equalTo("Bearer it-access-token"))
                .withRequestBody(matchingJsonPath("$.assetId", equalTo(String.valueOf(assetId))))
                .withRequestBody(matchingJsonPath("$.type", equalTo("DOWN")))
                .withRequestBody(matchingJsonPath("$.severity", equalTo("CRITICAL")))
                .withRequestBody(matchingJsonPath("$.message",
                        containing("HTTP check on port " + port + " failed 2 times"))));

        // Still down: nothing new until the repeat interval has passed.
        reconciler.reconcile();
        assertSignals(1);
        jdbc.update("UPDATE asset_signal_state SET signaled_at = '2000-01-01 00:00:00' WHERE asset_id = ?", assetId);
        reconciler.reconcile();
        assertSignals(2);

        // Recovery: the target comes back on the same port.
        startTarget(port);
        runCheck(checkId);
        reconciler.reconcile();
        assertSignals(3);
        REMOTE.verify(1, postRequestedFor(urlEqualTo(SIGNALS_PATH))
                .withRequestBody(matchingJsonPath("$.type", equalTo("RECOVERED"))));

        reconciler.reconcile();
        assertSignals(3);
    }

    @Test
    void undeliveredSignalIsRetriedOnTheNextRun() throws Exception {
        long assetId = createAsset("LOW");
        long checkId = createCheck(assetId, 1);
        target.stop(0);
        runCheck(checkId);

        incidentServiceResponds(503);
        reconciler.reconcile();
        assertThat(signaledStatus(assetId)).isNull();

        incidentServiceResponds(200);
        reconciler.reconcile();
        assertThat(signaledStatus(assetId)).isEqualTo("DOWN");
        REMOTE.verify(2, postRequestedFor(urlEqualTo(SIGNALS_PATH))
                .withRequestBody(matchingJsonPath("$.severity", equalTo("MEDIUM"))));
    }

    @Test
    void disablingADownAssetSignalsRecovered() throws Exception {
        long assetId = createAsset("MEDIUM");
        long checkId = createCheck(assetId, 1);
        target.stop(0);
        runCheck(checkId);
        reconciler.reconcile();
        assertThat(signaledStatus(assetId)).isEqualTo("DOWN");

        mvc.perform(put("/api/assets/{id}", assetId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson("off-" + assetId, "MEDIUM", false)))
                .andExpect(status().isOk());
        reconciler.reconcile();

        assertThat(signaledStatus(assetId)).isEqualTo("UP");
        REMOTE.verify(postRequestedFor(urlEqualTo(SIGNALS_PATH))
                .withRequestBody(matchingJsonPath("$.type", equalTo("RECOVERED")))
                .withRequestBody(matchingJsonPath("$.message", containing("disabled"))));
    }

    @Test
    void deletingADownAssetSignalsRecoveredUntilItIsDelivered() throws Exception {
        long assetId = createAsset("HIGH");
        long checkId = createCheck(assetId, 1);
        target.stop(0);
        runCheck(checkId);
        reconciler.reconcile();
        assertSignals(1);

        mvc.perform(delete("/api/assets/{id}", assetId).with(admin())).andExpect(status().isNoContent());
        incidentServiceResponds(503);
        reconciler.reconcile();
        incidentServiceResponds(200);
        reconciler.reconcile();
        reconciler.reconcile();

        REMOTE.verify(2, postRequestedFor(urlEqualTo(SIGNALS_PATH))
                .withRequestBody(matchingJsonPath("$.assetId", equalTo(String.valueOf(assetId))))
                .withRequestBody(matchingJsonPath("$.type", equalTo("RECOVERED")))
                .withRequestBody(matchingJsonPath("$.message", containing("deleted"))));
    }

    @Test
    void tokenIsRequestedWithClientCredentials() throws Exception {
        long assetId = createAsset("LOW");
        long checkId = createCheck(assetId, 1);
        target.stop(0);
        runCheck(checkId);
        reconciler.reconcile();

        assertThat(signaledStatus(assetId)).isEqualTo("DOWN");
        assertThat(REMOTE.findAll(postRequestedFor(urlEqualTo(TOKEN_PATH)))).allSatisfy(request ->
                assertThat(request.getBodyAsString()).contains("grant_type=client_credentials"));
    }

    private void startTarget(int onPort) throws IOException {
        target = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), onPort), 0);
        target.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        target.start();
    }

    private void incidentServiceResponds(int status) {
        REMOTE.stubFor(WireMock.post(urlEqualTo(SIGNALS_PATH)).willReturn(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"incidentId\":1,\"action\":\"OPENED\"}")));
    }

    private void assertSignals(int expected) {
        REMOTE.verify(expected, postRequestedFor(urlEqualTo(SIGNALS_PATH)));
    }

    private String signaledStatus(long assetId) {
        return jdbc.query("SELECT signaled_status FROM asset_signal_state WHERE asset_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, assetId);
    }

    private void runCheck(long checkId) {
        jdbc.update("UPDATE checks SET next_run_at = '2000-01-01 00:00:00' WHERE id = ?", checkId);
        scheduler.runDueChecks().join();
    }

    private long createAsset(String criticality) throws Exception {
        String response = mvc.perform(post("/api/assets").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assetJson(UUID.randomUUID().toString().substring(0, 8), criticality, true)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private static String assetJson(String suffix, String criticality, boolean enabled) {
        return """
                {"name":"signal-%s","host":"127.0.0.1","type":"SERVER","criticality":"%s","location":"HOME","enabled":%s}
                """.formatted(suffix, criticality, enabled);
    }

    private long createCheck(long assetId, int threshold) throws Exception {
        String body = """
                {"type":"HTTP","port":%d,"path":"/","intervalSeconds":10,"timeoutMs":1500,"failureThreshold":%d}
                """.formatted(port, threshold);
        String response = mvc.perform(post("/api/assets/{id}/checks", assetId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }
}
