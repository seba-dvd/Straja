package com.straja.intel;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.straja.intel.repository.ThreatLookupRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;

/** The whole service with a real MySQL and Redis; one WireMock server plays all three providers. */
@SpringBootTest
@AutoConfigureMockMvc
class IntelApiIT {

    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    static final WireMockServer PROVIDERS = new WireMockServer(wireMockConfig().dynamicPort());

    static {
        MYSQL.start();
        REDIS.start();
        PROVIDERS.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("straja.intel.abuse-ipdb.base-url", () -> PROVIDERS.baseUrl() + "/abuse");
        registry.add("straja.intel.abuse-ipdb.api-key", () -> "abuse-key");
        registry.add("straja.intel.virus-total.base-url", () -> PROVIDERS.baseUrl() + "/vt");
        registry.add("straja.intel.virus-total.api-key", () -> "vt-key");
        registry.add("straja.intel.virus-total.requests-per-minute", () -> 100);
        registry.add("straja.intel.geo-lite.base-url", () -> PROVIDERS.baseUrl() + "/geo");
        registry.add("straja.intel.geo-lite.account-id", () -> "42");
        registry.add("straja.intel.geo-lite.license-key", () -> "geo-key");
        registry.add("straja.intel.retry.backoff", () -> "5ms");
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    ThreatLookupRepository lookups;

    @BeforeEach
    void setUp() {
        redis.delete(Objects.requireNonNull(redis.keys("*")));
        lookups.deleteAllInBatch();
        PROVIDERS.resetAll();
        stub("/abuse/check", 200, """
                {"data":{"ipAddress":"8.8.8.8","isPublic":true,"abuseConfidenceScore":90,"countryCode":"NL",
                 "usageType":"Data Center/Web Hosting/Transit","isp":"Example ISP","isTor":false,
                 "totalReports":37,"numDistinctUsers":12,"lastReportedAt":"2026-12-20T10:00:00+00:00"}}""");
        stub("/vt/ip_addresses/8.8.8.8", 200, """
                {"data":{"id":"8.8.8.8","type":"ip_address","attributes":{"country":"DE","asn":64500,"as_owner":"VT Owner",
                 "last_analysis_stats":{"harmless":50,"malicious":4,"suspicious":0,"timeout":0,"undetected":40}}}}""");
        stub("/geo/city/8.8.8.8", 200, """
                {"city":{"names":{"en":"Amsterdam"}},"country":{"iso_code":"NL","names":{"en":"Netherlands"}},
                 "traits":{"autonomous_system_number":64501,"autonomous_system_organization":"Geo Owner","ip_address":"8.8.8.8"}}""");
    }

    @Test
    void mergesAllProvidersAndExplainsTheScore() throws Exception {
        lookup("8.8.8.8").andExpect(status().isOk())
                .andExpect(jsonPath("$.riskScore").value(70))
                .andExpect(jsonPath("$.riskLevel").value("MEDIUM"))
                .andExpect(jsonPath("$.countryCode").value("NL"))
                .andExpect(jsonPath("$.asn").value("AS64501"))
                .andExpect(jsonPath("$.networkOwner").value("Geo Owner"))
                .andExpect(jsonPath("$.cached").value(false))
                .andExpect(jsonPath("$.sources[0].source").value("ABUSEIPDB"))
                .andExpect(jsonPath("$.sources[0].contribution").value(54.0))
                .andExpect(jsonPath("$.sources[0].detail").value(containsString("37 abuse reports from 12 users")))
                .andExpect(jsonPath("$.sources[1].contribution").value(16.0))
                .andExpect(jsonPath("$.sources[1].detail").value(containsString("4 of 94 security engines")))
                .andExpect(jsonPath("$.sources[2].detail").value("Located in or near Amsterdam, Netherlands."));

        PROVIDERS.verify(getRequestedFor(urlPathEqualTo("/abuse/check")).withHeader("Key", equalTo("abuse-key"))
                .withQueryParam("ipAddress", equalTo("8.8.8.8")).withQueryParam("maxAgeInDays", equalTo("90")));
        PROVIDERS.verify(getRequestedFor(urlEqualTo("/vt/ip_addresses/8.8.8.8")).withHeader("x-apikey", equalTo("vt-key")));
        PROVIDERS.verify(getRequestedFor(urlEqualTo("/geo/city/8.8.8.8"))
                .withBasicAuth(new com.github.tomakehurst.wiremock.client.BasicCredentials("42", "geo-key")));
    }

    @Test
    void theSecondLookupComesFromTheCacheForADay() throws Exception {
        lookup("8.8.8.8").andExpect(jsonPath("$.cached").value(false));
        lookup("8.8.8.8").andExpect(jsonPath("$.cached").value(true)).andExpect(jsonPath("$.riskScore").value(70))
                .andExpect(jsonPath("$.sources[0].contribution").value(54.0));

        PROVIDERS.verify(3, anyRequestedFor(anyUrl()));
        assertThat(cacheTtlMinutes()).isBetween(23 * 60L, 24 * 60L);
    }

    @Test
    void aFailedProviderIsLeftOutAndAskedAgainSoon() throws Exception {
        stub("/vt/ip_addresses/8.8.8.8", 500, "{}");

        lookup("8.8.8.8").andExpect(status().isOk())
                .andExpect(jsonPath("$.riskScore").value(90))
                .andExpect(jsonPath("$.riskLevel").value("HIGH"))
                .andExpect(jsonPath("$.sources[1].status").value("FAILED"));

        assertThat(cacheTtlMinutes()).isLessThanOrEqualTo(10);
    }

    @Test
    void ipv6IsSentAsOneAddress() throws Exception {
        stub("/vt/ip_addresses/2001:4860:4860:0:0:0:0:8888", 404, "{}");
        stub("/geo/city/2001:4860:4860:0:0:0:0:8888", 404, "{}");

        lookup("2001:4860:4860::8888").andExpect(status().isOk())
                .andExpect(jsonPath("$.riskScore").value(90))
                .andExpect(jsonPath("$.countryCode").value("NL"))
                .andExpect(jsonPath("$.sources[1].status").value("NO_DATA"));
        PROVIDERS.verify(getRequestedFor(urlPathEqualTo("/abuse/check"))
                .withQueryParam("ipAddress", equalTo("2001:4860:4860:0:0:0:0:8888")));
    }

    @Test
    void privateAddressesNeverLeaveStraja() throws Exception {
        lookup("192.168.1.1").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("private or reserved")));
        lookup("example.com").andExpect(status().isUnprocessableContent());

        PROVIDERS.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void recentLookupsKeepOneRowPerAddress() throws Exception {
        lookup("8.8.8.8");
        redis.delete(Objects.requireNonNull(redis.keys("*")));
        lookup("8.8.8.8");

        mvc.perform(get("/api/intel/lookups").with(role("VIEWER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].ip").value("8.8.8.8"))
                .andExpect(jsonPath("$.content[0].riskLevel").value("MEDIUM"))
                .andExpect(jsonPath("$.content[0].networkOwner").value("Geo Owner"));
    }

    @Test
    void whenEveryProviderFailsTheLastRealResultIsKept() throws Exception {
        lookup("8.8.8.8");
        redis.delete(Objects.requireNonNull(redis.keys("*")));
        PROVIDERS.resetAll();
        PROVIDERS.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(anyUrl()).willReturn(aResponse().withStatus(403)));

        lookup("8.8.8.8").andExpect(status().isOk()).andExpect(jsonPath("$.riskScore").isEmpty())
                .andExpect(jsonPath("$.riskLevel").value("UNKNOWN"));

        assertThat(redis.keys("*")).isEmpty();
        assertThat(lookups.findAll()).singleElement().satisfies(row -> assertThat(row.getRiskScore()).isEqualTo(70));
    }

    @Test
    void onlyAnalystsMaySpendTheQuota() throws Exception {
        mvc.perform(get("/api/intel/ip/8.8.8.8")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/intel/ip/8.8.8.8").with(role("VIEWER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/intel/lookups").with(jwt())).andExpect(status().isForbidden());
        mvc.perform(get("/api/intel/status").with(role("VIEWER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.lookupsAvailable").value(true))
                .andExpect(jsonPath("$.configured.length()").value(3));

        PROVIDERS.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void internalLookupsNeedTheMachinePermission() throws Exception {
        mvc.perform(get("/internal/intel/ip/8.8.8.8")
                        .with(jwt().authorities(new SimpleGrantedAuthority("PERM_intel.lookup"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskScore").isNumber())
                .andExpect(jsonPath("$.countryCode").value("NL"));
        mvc.perform(get("/api/intel/lookups").with(jwt().authorities(new SimpleGrantedAuthority("PERM_intel.lookup"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/internal/intel/ip/8.8.8.8")
                        .with(jwt().authorities(new SimpleGrantedAuthority("PERM_events.ingest"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalPathsAreClosedAndHealthIsOpen() throws Exception {
        mvc.perform(get("/internal/intel/ip/8.8.8.8").with(role("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    private ResultActions lookup(String ip) throws Exception {
        return mvc.perform(get("/api/intel/ip/{ip}", ip).with(role("ANALYST")));
    }

    private long cacheTtlMinutes() {
        String key = Objects.requireNonNull(redis.keys("*")).iterator().next();
        return redis.getExpire(key, TimeUnit.MINUTES);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static void stub(String path, int status, String body) {
        PROVIDERS.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathEqualTo(path))
                .willReturn(aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody(body)));
    }
}
