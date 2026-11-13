package com.straja.incident.alert;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The Telegram API is always WireMock here; tests never reach the internet. */
class TelegramAlertSenderTest {

    private static final String TOKEN = "123456:TEST-TOKEN";
    private static final String PATH = "/bot" + TOKEN + "/sendMessage";

    private WireMockServer telegram;
    private TelegramAlertSender sender;

    @BeforeEach
    void setUp() {
        telegram = new WireMockServer(wireMockConfig().dynamicPort());
        telegram.start();
        sender = new TelegramAlertSender(properties(telegram.baseUrl(), TOKEN, "-100123"));
    }

    @AfterEach
    void tearDown() {
        telegram.stop();
    }

    @Test
    void postsChatIdAndTextAsJson() {
        telegram.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(200).withBody("{\"ok\":true}")));

        sender.send("Asset demo-nginx is DOWN");

        telegram.verify(postRequestedFor(urlEqualTo(PATH))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(matchingJsonPath("$.chat_id", equalTo("-100123")))
                .withRequestBody(matchingJsonPath("$.text", equalTo("Asset demo-nginx is DOWN"))));
    }

    @Test
    void serverErrorIsRetryableAndNeverLeaksTheToken() {
        telegram.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(502)));

        AlertDeliveryException error = catchThrowableOfType(AlertDeliveryException.class, () -> sender.send("x"));

        assertThat(error.isRetryable()).isTrue();
        assertThat(error.getMessage()).isEqualTo("Telegram responded with HTTP 502").doesNotContain(TOKEN);
    }

    @Test
    void rateLimitIsRetryable() {
        telegram.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(429)));

        assertThat(catchThrowableOfType(AlertDeliveryException.class, () -> sender.send("x")).isRetryable()).isTrue();
    }

    @Test
    void clientErrorIsNotRetryable() {
        telegram.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(401)
                .withBody("{\"ok\":false,\"description\":\"Unauthorized\"}")));

        AlertDeliveryException error = catchThrowableOfType(AlertDeliveryException.class, () -> sender.send("x"));

        assertThat(error.isRetryable()).isFalse();
        assertThat(error.getMessage()).doesNotContain(TOKEN);
    }

    @Test
    void connectionFailureIsRetryableAndNeverLeaksTheToken() {
        telegram.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        assertThatThrownBy(() -> sender.send("x"))
                .isInstanceOfSatisfying(AlertDeliveryException.class, error -> {
                    assertThat(error.isRetryable()).isTrue();
                    assertThat(error.getMessage()).startsWith("Telegram unreachable").doesNotContain(TOKEN);
                });
    }

    @Test
    void notConfiguredWithoutTokenOrChat() {
        assertThat(new TelegramAlertSender(properties(telegram.baseUrl(), "", "-1")).isConfigured()).isFalse();
        assertThat(new TelegramAlertSender(properties(telegram.baseUrl(), TOKEN, " ")).isConfigured()).isFalse();
        assertThat(sender.isConfigured()).isTrue();
    }

    @Test
    void propertiesToStringHidesTheToken() {
        assertThat(properties("https://api.telegram.org", TOKEN, "-1").toString()).doesNotContain(TOKEN);
    }

    static AlertProperties properties(String baseUrl, String token, String chatId) {
        return new AlertProperties(
                new AlertProperties.Telegram(baseUrl, token, chatId, Duration.ofSeconds(2), Duration.ofSeconds(2)),
                new AlertProperties.Retry(3, Duration.ofMillis(5)),
                new AlertProperties.CircuitBreaker(50, 5, 10, Duration.ofSeconds(30)));
    }
}
