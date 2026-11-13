package com.straja.incident.alert;

import java.time.Clock;
import java.util.List;

import com.straja.incident.domain.Alert;
import com.straja.incident.domain.AlertStatus;
import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentAlertRequested;
import com.straja.incident.repository.AlertRepository;
import com.straja.incident.repository.IncidentRepository;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends notifications after the incident change has been committed, off the request thread.
 * Each channel is wrapped in a Resilience4j retry and circuit breaker; every attempt ends in an
 * {@code alerts} row (SENT, FAILED or SKIPPED), so the outcome is visible through the API.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final List<AlertSender> senders;
    private final IncidentRepository incidents;
    private final AlertRepository alerts;
    private final Clock clock;
    private final Retry retry;
    private final CircuitBreaker circuitBreaker;

    public AlertService(List<AlertSender> senders, IncidentRepository incidents, AlertRepository alerts,
                        AlertProperties properties, Clock clock) {
        this.senders = senders;
        this.incidents = incidents;
        this.alerts = alerts;
        this.clock = clock;
        this.retry = Retry.of("alerts", RetryConfig.custom()
                .maxAttempts(properties.retry().maxAttempts())
                .waitDuration(properties.retry().backoff())
                .retryOnException(error -> error instanceof AlertDeliveryException e && e.isRetryable())
                .build());
        this.circuitBreaker = CircuitBreaker.of("alerts", CircuitBreakerConfig.custom()
                .failureRateThreshold(properties.circuitBreaker().failureRatePercent())
                .minimumNumberOfCalls(properties.circuitBreaker().minimumCalls())
                .slidingWindowSize(properties.circuitBreaker().windowSize())
                .waitDurationInOpenState(properties.circuitBreaker().openDuration())
                .build());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAlertRequested(IncidentAlertRequested request) {
        try {
            incidents.findById(request.incidentId()).ifPresent(incident -> notifyAll(incident, request));
        } catch (RuntimeException e) {
            log.error("Alerting for incident {} failed unexpectedly", request.incidentId(), e);
        }
    }

    private void notifyAll(Incident incident, IncidentAlertRequested request) {
        String text = AlertMessageFormatter.format(incident, request.trigger(), request.actor());
        for (AlertSender sender : senders) {
            AlertStatus status;
            String detail;
            if (!sender.isConfigured()) {
                status = AlertStatus.SKIPPED;
                detail = sender.channel() + " is not configured";
                log.info("Alert for incident {} ({}) skipped: {}. Message: {}", incident.getId(), request.trigger(),
                        detail, text.replace('\n', ' '));
            } else {
                try {
                    CircuitBreaker.decorateRunnable(circuitBreaker,
                            Retry.decorateRunnable(retry, () -> sender.send(text))).run();
                    status = AlertStatus.SENT;
                    detail = null;
                    log.info("Alert for incident {} ({}) sent via {}", incident.getId(), request.trigger(),
                            sender.channel());
                } catch (AlertDeliveryException e) {
                    status = AlertStatus.FAILED;
                    detail = e.getMessage();
                    log.warn("Alert for incident {} ({}) via {} failed: {}", incident.getId(), request.trigger(),
                            sender.channel(), detail);
                } catch (CallNotPermittedException e) {
                    status = AlertStatus.FAILED;
                    detail = "Circuit breaker is open; not attempted";
                    log.warn("Alert for incident {} ({}) via {} not attempted: circuit breaker open",
                            incident.getId(), request.trigger(), sender.channel());
                }
            }
            alerts.save(new Alert(incident.getId(), sender.channel(), request.trigger(), status, detail,
                    clock.instant()));
        }
    }
}
