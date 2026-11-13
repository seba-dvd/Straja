package com.straja.monitor.service;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.straja.monitor.IntegrationTest;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/** Drives the scheduler by hand against a loopback HTTP server: UP, then DOWN after the failure threshold. */
class CheckSchedulerIT extends IntegrationTest {

    @Autowired
    CheckScheduler scheduler;

    @Autowired
    JdbcTemplate jdbc;

    private HttpServer server;
    private int port;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
        // Checks left behind by other tests must not run here.
        jdbc.update("UPDATE checks SET enabled = FALSE");
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void recordsResultsAndTurnsDownAfterThreshold() throws Exception {
        long assetId = createAsset("127.0.0.1", true);
        long checkId = createHttpCheck(assetId, 2);

        runDue(checkId);
        mvc.perform(get("/api/assets/{id}/status", assetId).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overall").value("UP"))
                .andExpect(jsonPath("$.checks[0].currentStatus").value("UP"));

        server.stop(0);
        runDue(checkId);
        mvc.perform(get("/api/assets/{id}/status", assetId).with(viewer()))
                .andExpect(jsonPath("$.overall").value("DEGRADED"))
                .andExpect(jsonPath("$.checks[0].consecutiveFailures").value(1))
                .andExpect(jsonPath("$.checks[0].failing").value(false));

        runDue(checkId);
        mvc.perform(get("/api/assets/{id}/status", assetId).with(viewer()))
                .andExpect(jsonPath("$.overall").value("DOWN"))
                .andExpect(jsonPath("$.checks[0].failing").value(true));

        mvc.perform(get("/api/checks/{id}/results", checkId).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].status").value("DOWN"))
                .andExpect(jsonPath("$.content[2].status").value("UP"))
                .andExpect(jsonPath("$.content[2].latencyMs").isNumber());

        mvc.perform(get("/api/assets/{id}/uptime?window=24h", assetId).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalResults").value(3))
                .andExpect(jsonPath("$.downResults").value(2))
                .andExpect(jsonPath("$.uptimePercent").value(33.33));
    }

    @Test
    void checkIsNotRunBeforeItIsDue() throws Exception {
        long assetId = createAsset("127.0.0.1", true);
        long checkId = createHttpCheck(assetId, 3);

        scheduler.runDueChecks().join();
        scheduler.runDueChecks().join();

        mvc.perform(get("/api/checks/{id}/results", checkId).with(viewer()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void disabledAssetIsNotProbed() throws Exception {
        long assetId = createAsset("127.0.0.1", false);
        long checkId = createHttpCheck(assetId, 3);

        runDue(checkId);

        mvc.perform(get("/api/checks/{id}/results", checkId).with(viewer()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/assets/{id}/status", assetId).with(viewer()))
                .andExpect(jsonPath("$.overall").value("UNKNOWN"));
    }

    @Test
    void uptimeWithoutResultsIsNullAndBadWindowIsRejected() throws Exception {
        long assetId = createAsset("127.0.0.1", true);

        mvc.perform(get("/api/assets/{id}/uptime", assetId).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.window").value("24h"))
                .andExpect(jsonPath("$.uptimePercent").isEmpty());
        mvc.perform(get("/api/assets/{id}/uptime?window=1y", assetId).with(viewer()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/assets/{id}/uptime", 999_999).with(viewer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void updatingACheckResetsItsStreak() throws Exception {
        long assetId = createAsset("127.0.0.1", true);
        long checkId = createHttpCheck(assetId, 1);
        server.stop(0);
        runDue(checkId);

        mvc.perform(put("/api/checks/{id}", checkId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(checkJson(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consecutiveFailures").value(0));
    }

    private void runDue(long checkId) {
        jdbc.update("UPDATE checks SET next_run_at = '2000-01-01 00:00:00' WHERE id = ?", checkId);
        scheduler.runDueChecks().join();
    }

    private long createAsset(String host, boolean enabled) throws Exception {
        String body = """
                {"name":"sched-%s","host":"%s","type":"SERVER","criticality":"LOW","location":"HOME","enabled":%s}
                """.formatted(UUID.randomUUID().toString().substring(0, 8), host, enabled);
        String response = mvc.perform(post("/api/assets").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private long createHttpCheck(long assetId, int threshold) throws Exception {
        String response = mvc.perform(post("/api/assets/{id}/checks", assetId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(checkJson(threshold)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String checkJson(int threshold) {
        return """
                {"type":"HTTP","port":%d,"path":"/","intervalSeconds":10,"timeoutMs":1500,"failureThreshold":%d}
                """.formatted(port, threshold);
    }
}
