package com.straja.incident;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class IncidentApiIT extends IntegrationTest {

    /** Each test uses its own asset id so incidents of different tests never deduplicate into each other. */
    private static final AtomicLong ASSET_IDS = new AtomicLong(System.nanoTime() % 1_000_000 * 1_000);

    @Test
    void downOpensOneIncidentRepeatsDeduplicateAndRecoveryAutoResolves() throws Exception {
        long assetId = ASSET_IDS.incrementAndGet();

        long incidentId = incidentIdOf(signal(assetId, "DOWN", "HTTP check failed 3 times")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("OPENED")));

        signal(assetId, "DOWN", "still failing")
                .andExpect(jsonPath("$.action").value("DEDUPLICATED"))
                .andExpect(jsonPath("$.incidentId").value(incidentId));
        signal(assetId, "DOWN", null).andExpect(jsonPath("$.action").value("DEDUPLICATED"));

        mvc.perform(get("/api/incidents?status=OPEN&assetId=" + assetId).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].occurrenceCount").value(3))
                .andExpect(jsonPath("$.content[0].severity").value("HIGH"))
                .andExpect(jsonPath("$.content[0].title").value("Asset asset-" + assetId + " is DOWN"))
                .andExpect(jsonPath("$.content[0].dedupKey").value(assetId + ":ASSET_DOWN"));

        signal(assetId, "RECOVERED", "all checks UP")
                .andExpect(jsonPath("$.action").value("RESOLVED"))
                .andExpect(jsonPath("$.incidentId").value(incidentId));

        mvc.perform(get("/api/incidents/{id}", incidentId).with(viewer()))
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").isString());

        mvc.perform(get("/api/incidents/{id}/events", incidentId).with(viewer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].action").value("OPENED"))
                .andExpect(jsonPath("$.content[0].actor").value("client:monitor-service"))
                .andExpect(jsonPath("$.content[0].comment").value("HTTP check failed 3 times"))
                .andExpect(jsonPath("$.content[1].action").value("DEDUPLICATED"))
                .andExpect(jsonPath("$.content[3].action").value("AUTO_RESOLVED"));

        // A new outage after the resolution opens a new incident.
        signal(assetId, "DOWN", null).andExpect(jsonPath("$.action").value("OPENED"));
        mvc.perform(get("/api/incidents?assetId=" + assetId).with(viewer()))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void recoveredWithoutOpenIncidentIsIgnored() throws Exception {
        signal(ASSET_IDS.incrementAndGet(), "RECOVERED", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("IGNORED"))
                .andExpect(jsonPath("$.incidentId").isEmpty());
    }

    @Test
    void concurrentDownSignalsCreateExactlyOneIncident() throws Exception {
        long assetId = ASSET_IDS.incrementAndGet();
        int callers = 12;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> actions = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(callers)) {
            for (int i = 0; i < callers; i++) {
                Callable<String> call = () -> {
                    start.await();
                    return JsonPath.read(signal(assetId, "DOWN", null).andExpect(status().isOk())
                            .andReturn().getResponse().getContentAsString(), "$.action");
                };
                actions.add(pool.submit(call));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> action : actions) {
                results.add(action.get());
            }
            assertThat(results).filteredOn("OPENED"::equals).hasSize(1);
            assertThat(results).filteredOn("DEDUPLICATED"::equals).hasSize(callers - 1);
        }

        mvc.perform(get("/api/incidents?assetId=" + assetId).with(viewer()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].occurrenceCount").value(callers));
    }

    @Test
    void analystAcknowledgesCommentsAndResolves() throws Exception {
        long incidentId = incidentIdOf(signal(ASSET_IDS.incrementAndGet(), "DOWN", null));

        mvc.perform(post("/api/incidents/{id}/ack", incidentId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"looking into it\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.ackedAt").isString());

        mvc.perform(post("/api/incidents/{id}/ack", incidentId).with(analyst()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mvc.perform(post("/api/incidents/{id}/comments", incidentId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"container was stopped\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action").value("COMMENTED"))
                .andExpect(jsonPath("$.actor").value("analyst"));

        mvc.perform(post("/api/incidents/{id}/resolve", incidentId).with(analyst()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        mvc.perform(post("/api/incidents/{id}/resolve", incidentId).with(analyst()))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/incidents/{id}/events", incidentId).with(viewer()))
                .andExpect(jsonPath("$.content[*].action").value(
                        org.hamcrest.Matchers.contains("OPENED", "ACKNOWLEDGED", "COMMENTED", "RESOLVED")))
                .andExpect(jsonPath("$.content[1].actor").value("analyst"))
                .andExpect(jsonPath("$.content[1].comment").value("looking into it"));
    }

    @Test
    void telegramIsNotifiedOnceWhenOpenedAndOnceWhenResolved() throws Exception {
        long assetId = ASSET_IDS.incrementAndGet();
        long incidentId = incidentIdOf(signal(assetId, "DOWN", null));
        signal(assetId, "DOWN", null);
        signal(assetId, "DOWN", null);

        awaitAlerts(incidentId, 1);
        mvc.perform(get("/api/incidents/{id}/alerts", incidentId).with(viewer()))
                .andExpect(jsonPath("$.content[0].channel").value("TELEGRAM"))
                .andExpect(jsonPath("$.content[0].trigger").value("OPENED"))
                .andExpect(jsonPath("$.content[0].status").value("SENT"))
                .andExpect(jsonPath("$.content[0].sentAt").isString());
        TELEGRAM.verify(1, postRequestedFor(urlEqualTo(TELEGRAM_PATH))
                .withRequestBody(containing("Asset asset-" + assetId + " is DOWN")));

        signal(assetId, "RECOVERED", null);
        awaitAlerts(incidentId, 2);
        mvc.perform(get("/api/incidents/{id}/alerts", incidentId).with(viewer()))
                .andExpect(jsonPath("$.content[1].trigger").value("RESOLVED"))
                .andExpect(jsonPath("$.content[1].status").value("SENT"));
        TELEGRAM.verify(2, postRequestedFor(urlEqualTo(TELEGRAM_PATH)));
    }

    @Test
    void failedDeliveryIsRetriedThenRecordedAsFailedWithoutLeakingTheToken() throws Exception {
        TELEGRAM.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlEqualTo(TELEGRAM_PATH)).willReturn(aResponse().withStatus(500)));

        long incidentId = incidentIdOf(signal(ASSET_IDS.incrementAndGet(), "DOWN", null));

        awaitAlerts(incidentId, 1);
        String alerts = mvc.perform(get("/api/incidents/{id}/alerts", incidentId).with(viewer()))
                .andExpect(jsonPath("$.content[0].status").value("FAILED"))
                .andExpect(jsonPath("$.content[0].detail").value("Telegram responded with HTTP 500"))
                .andExpect(jsonPath("$.content[0].sentAt").isEmpty())
                .andReturn().getResponse().getContentAsString();
        assertThat(alerts).doesNotContain(TELEGRAM_TOKEN);
        TELEGRAM.verify(3, postRequestedFor(urlEqualTo(TELEGRAM_PATH)));
    }

    @Test
    void signalsNeedTheMachinePermission() throws Exception {
        String body = signalJson(ASSET_IDS.incrementAndGet(), "DOWN", null);

        mvc.perform(post("/internal/incidents/signals").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/internal/incidents/signals").with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post("/internal/incidents/signals").with(user("admin", "ADMIN", "ANALYST", "VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(get("/internal/anything-else").with(monitorService()))
                .andExpect(status().isForbidden());
    }

    @Test
    void rolesAreEnforcedOnThePublicApi() throws Exception {
        long incidentId = incidentIdOf(signal(ASSET_IDS.incrementAndGet(), "DOWN", null));

        mvc.perform(get("/api/incidents")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/incidents/{id}/ack", incidentId).with(viewer())).andExpect(status().isForbidden());
        mvc.perform(post("/api/incidents/{id}/resolve", incidentId).with(viewer())).andExpect(status().isForbidden());
        mvc.perform(get("/api/incidents").with(monitorService())).andExpect(status().isForbidden());
    }

    @Test
    void invalidRequestsReturnProblemDetails() throws Exception {
        mvc.perform(post("/internal/incidents/signals").with(monitorService())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assetId\":-1,\"type\":\"DOWN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasKey("assetId")))
                .andExpect(jsonPath("$.errors", hasKey("assetName")));

        signal(ASSET_IDS.incrementAndGet(), "NEW_OPEN_PORT", null).andExpect(status().isUnprocessableContent());

        mvc.perform(get("/api/incidents/{id}", 999_999_999).with(viewer())).andExpect(status().isNotFound());
        mvc.perform(get("/api/incidents?status=BOGUS").with(viewer())).andExpect(status().isBadRequest());

        long incidentId = incidentIdOf(signal(ASSET_IDS.incrementAndGet(), "DOWN", null));
        mvc.perform(post("/api/incidents/{id}/comments", incidentId).with(analyst())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tlsExpiringOpensItsOwnIncidentNextToAssetDown() throws Exception {
        long assetId = ASSET_IDS.incrementAndGet();
        signal(assetId, "DOWN", null).andExpect(jsonPath("$.action").value("OPENED"));
        signal(assetId, "TLS_EXPIRING", "Certificate expires in 5 days").andExpect(jsonPath("$.action").value("OPENED"));

        mvc.perform(get("/api/incidents?status=OPEN&severity=MEDIUM&assetId=" + assetId).with(viewer()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("TLS_EXPIRING"));
    }

    private ResultActions signal(long assetId, String type, String message) throws Exception {
        return mvc.perform(post("/internal/incidents/signals").with(monitorService())
                .contentType(MediaType.APPLICATION_JSON).content(signalJson(assetId, type, message)));
    }

    private static String signalJson(long assetId, String type, String message) {
        String messageField = message == null ? "" : ",\"message\":\"" + message + "\"";
        return "{\"assetId\":" + assetId + ",\"assetName\":\"asset-" + assetId + "\",\"type\":\"" + type + "\""
                + messageField + "}";
    }

    private static long incidentIdOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.incidentId"))
                .longValue();
    }

    private void awaitAlerts(long incidentId, int expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                mvc.perform(get("/api/incidents/{id}/alerts", incidentId).with(viewer()))
                        .andExpect(jsonPath("$.totalElements").value(expected)));
    }
}
