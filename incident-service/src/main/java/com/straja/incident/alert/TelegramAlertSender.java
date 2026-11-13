package com.straja.incident.alert;

import java.net.URI;
import java.net.http.HttpClient;
import java.util.Map;

import com.straja.incident.domain.AlertChannel;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends plain-text messages through the Telegram Bot API ({@code POST /bot<token>/sendMessage}).
 * The bot token is part of the URL, so nothing derived from the request URL or from exception
 * messages is ever logged or stored: errors are reduced to a status code or an exception type.
 */
@Component
public class TelegramAlertSender implements AlertSender {

    private static final int TOO_MANY_REQUESTS = 429;

    private final AlertProperties.Telegram telegram;
    private final RestClient client;

    public TelegramAlertSender(AlertProperties properties) {
        this.telegram = properties.telegram();
        // HTTP/1.1 only: no cleartext h2c upgrade attempts against proxies or test doubles.
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(telegram.connectTimeout())
                .build());
        requestFactory.setReadTimeout(telegram.readTimeout());
        this.client = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Override
    public AlertChannel channel() {
        return AlertChannel.TELEGRAM;
    }

    @Override
    public boolean isConfigured() {
        return telegram.isConfigured();
    }

    @Override
    public void send(String text) {
        URI uri;
        try {
            // Built literally: template expansion would percent-encode the ':' that every bot token contains.
            uri = URI.create(telegram.baseUrl() + "/bot" + telegram.botToken() + "/sendMessage");
        } catch (IllegalArgumentException e) {
            throw new AlertDeliveryException("Telegram bot token or base URL is malformed", false);
        }
        try {
            client.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("chat_id", telegram.chatId(), "text", text, "disable_web_page_preview", true))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            HttpStatusCode status = e.getStatusCode();
            boolean retryable = status.is5xxServerError() || status.value() == TOO_MANY_REQUESTS;
            throw new AlertDeliveryException("Telegram responded with HTTP " + status.value(), retryable);
        } catch (RestClientException e) {
            Throwable cause = e.getMostSpecificCause();
            throw new AlertDeliveryException("Telegram unreachable (" + cause.getClass().getSimpleName() + ")", true);
        }
    }
}
