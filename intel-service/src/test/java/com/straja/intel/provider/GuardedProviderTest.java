package com.straja.intel.provider;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.straja.intel.config.IntelProperties;
import com.straja.intel.domain.PublicIp;
import com.straja.intel.domain.SourceResult;
import com.straja.intel.domain.SourceStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/** How a failing provider is handled. Providers are always WireMock here; tests never reach the internet. */
class GuardedProviderTest {

    private static final String KEY = "TEST-SECRET-KEY";
    private static final PublicIp IP = PublicIp.parse("8.8.8.8");

    private WireMockServer server;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void retriesAServerErrorAndThenReportsIt() {
        answer(aResponse().withStatus(503));

        SourceResult result = provider(Map.of()).lookup(IP).result();

        assertThat(result.status()).isEqualTo(SourceStatus.FAILED);
        assertThat(result.score()).isNull();
        assertThat(result.detail()).isEqualTo("The provider answered with HTTP 503.");
        server.verify(2, getRequestedFor(anyUrl()));
    }

    @Test
    void doesNotRetryARejectedKeyOrAnExhaustedQuota() {
        answer(aResponse().withStatus(401).withBody(KEY));
        assertThat(provider(Map.of()).lookup(IP).result().detail()).contains("rejected").doesNotContain(KEY);
        answer(aResponse().withStatus(429));
        assertThat(provider(Map.of()).lookup(IP).result().detail()).contains("limit is used up");
        server.verify(2, getRequestedFor(anyUrl()));
    }

    @Test
    void survivesBrokenAnswers() {
        answer(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
        assertThat(provider(Map.of()).lookup(IP).result().status()).isEqualTo(SourceStatus.FAILED);
        answer(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody("{not json"));
        assertThat(provider(Map.of()).lookup(IP).result().status()).isEqualTo(SourceStatus.FAILED);
        answer(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody("{}"));
        assertThat(provider(Map.of()).lookup(IP).result().status()).isEqualTo(SourceStatus.FAILED);
    }

    @Test
    void stopsAskingAProviderThatKeepsFailing() {
        answer(aResponse().withStatus(400));
        GuardedProvider provider = provider(Map.of());
        for (int i = 0; i < 5; i++) {
            provider.lookup(IP);
        }

        assertThat(provider.lookup(IP).result().detail()).contains("paused");
        server.verify(5, getRequestedFor(anyUrl()));
    }

    @Test
    void staysInsideItsOwnRequestLimit() {
        answer(aResponse().withStatus(404));
        GuardedProvider provider = provider(Map.of("straja.intel.abuse-ipdb.requests-per-minute", "1"));

        assertThat(provider.lookup(IP).result().status()).isEqualTo(SourceStatus.NO_DATA);
        assertThat(provider.lookup(IP).result().detail()).contains("own limit of 1");
        server.verify(1, getRequestedFor(anyUrl()));
    }

    @Test
    void isNeverAskedWithoutAKey() {
        assertThat(provider(Map.of("straja.intel.abuse-ipdb.api-key", " ")).lookup(IP).result().status())
                .isEqualTo(SourceStatus.NOT_CONFIGURED);
        server.verify(0, getRequestedFor(anyUrl()));
    }

    @Test
    void neverShowsTheKey() {
        String malformed = KEY + "\nX: y";
        assertThat(provider(Map.of("straja.intel.abuse-ipdb.api-key", malformed)).lookup(IP).result().detail())
                .doesNotContain(KEY);
        assertThat(properties(Map.of("straja.intel.virus-total.api-key", KEY, "straja.intel.geo-lite.account-id", "1",
                "straja.intel.geo-lite.license-key", KEY)).toString()).contains("configured=true").doesNotContain(KEY);
    }

    private void answer(ResponseDefinitionBuilder response) {
        server.stubFor(get(anyUrl()).willReturn(response));
    }

    private GuardedProvider provider(Map<String, String> overrides) {
        IntelProperties properties = properties(overrides);
        return new GuardedProvider(new AbuseIpDbProvider(properties), properties);
    }

    private IntelProperties properties(Map<String, String> overrides) {
        Map<String, String> values = new HashMap<>(Map.of(
                "straja.intel.abuse-ipdb.base-url", server.baseUrl(),
                "straja.intel.abuse-ipdb.api-key", KEY,
                "straja.intel.retry.backoff", "5ms",
                "straja.intel.http.read-timeout", "2s"));
        values.putAll(overrides);
        return new Binder(new MapConfigurationPropertySource(values)).bind("straja.intel", IntelProperties.class).get();
    }
}
