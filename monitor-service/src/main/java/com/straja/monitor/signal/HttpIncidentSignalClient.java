package com.straja.monitor.signal;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Posts signals to incident-service with a Keycloak client-credentials token (added by the RestClient's
 * OAuth2 interceptor). A circuit breaker stops the per-tick retries from hammering a service that is down.
 * Error messages carry a status code or exception type only, never tokens or bodies.
 */
public class HttpIncidentSignalClient implements IncidentSignalClient {

    static final String SIGNALS_PATH = "/internal/incidents/signals";

    private final RestClient client;
    private final CircuitBreaker circuitBreaker;

    public HttpIncidentSignalClient(RestClient client, SignalProperties properties) {
        this.client = client;
        this.circuitBreaker = CircuitBreaker.of("incident-signals", CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .minimumNumberOfCalls(4)
                .slidingWindowSize(8)
                .waitDurationInOpenState(properties.breakerOpenDuration())
                .build());
    }

    @Override
    public void send(SignalPayload signal) {
        try {
            circuitBreaker.executeRunnable(() -> post(signal));
        } catch (CallNotPermittedException e) {
            throw new SignalDeliveryException("incident-service circuit breaker is open");
        }
    }

    private void post(SignalPayload signal) {
        try {
            client.post().uri(SIGNALS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(signal)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw new SignalDeliveryException("incident-service responded with HTTP " + e.getStatusCode().value());
        } catch (OAuth2AuthorizationException e) {
            throw new SignalDeliveryException("could not obtain an access token (" + e.getError().getErrorCode() + ")");
        } catch (RestClientException e) {
            throw new SignalDeliveryException("incident-service unreachable ("
                    + e.getMostSpecificCause().getClass().getSimpleName() + ")");
        }
    }
}
