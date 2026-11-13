package com.straja.incident.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import com.straja.incident.domain.Alert;
import com.straja.incident.domain.AlertChannel;
import com.straja.incident.domain.AlertStatus;
import com.straja.incident.domain.AlertTrigger;
import com.straja.incident.domain.Incident;
import com.straja.incident.domain.IncidentAlertRequested;
import com.straja.incident.domain.IncidentSource;
import com.straja.incident.domain.IncidentType;
import com.straja.incident.domain.Severity;
import com.straja.incident.repository.AlertRepository;
import com.straja.incident.repository.IncidentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AlertServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private final IncidentRepository incidents = mock(IncidentRepository.class);
    private final AlertRepository alerts = mock(AlertRepository.class);

    @BeforeEach
    void incidentExists() {
        Incident incident = Incident.open(7L, "demo-nginx", IncidentSource.MONITOR, IncidentType.ASSET_DOWN,
                Severity.HIGH, "Asset demo-nginx is DOWN", null, NOW);
        when(incidents.findById(1L)).thenReturn(Optional.of(incident));
        when(alerts.save(any(Alert.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void unconfiguredChannelIsRecordedAsSkippedAndNothingIsSent() {
        FakeSender sender = new FakeSender(false);

        Alert alert = notifyWith(sender);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.SKIPPED);
        assertThat(alert.getSentAt()).isNull();
        assertThat(sender.attempts).isZero();
    }

    @Test
    void successIsRecordedAsSentWithTheFormattedMessage() {
        FakeSender sender = new FakeSender(true);

        Alert alert = notifyWith(sender);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.SENT);
        assertThat(alert.getSentAt()).isEqualTo(NOW);
        assertThat(alert.getTriggerEvent()).isEqualTo(AlertTrigger.OPENED);
        assertThat(sender.lastText).contains("[HIGH] Asset demo-nginx is DOWN").contains("ASSET_DOWN");
    }

    @Test
    void retryableFailuresAreRetriedUntilSuccess() {
        FakeSender sender = new FakeSender(true,
                new AlertDeliveryException("Telegram responded with HTTP 502", true),
                new AlertDeliveryException("Telegram unreachable (ConnectException)", true));

        Alert alert = notifyWith(sender);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.SENT);
        assertThat(sender.attempts).isEqualTo(3);
    }

    @Test
    void givesUpAfterMaxAttemptsAndRecordsTheSafeReason() {
        FakeSender sender = new FakeSender(true,
                new AlertDeliveryException("Telegram responded with HTTP 502", true),
                new AlertDeliveryException("Telegram responded with HTTP 502", true),
                new AlertDeliveryException("Telegram responded with HTTP 503", true));

        Alert alert = notifyWith(sender);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.FAILED);
        assertThat(alert.getDetail()).isEqualTo("Telegram responded with HTTP 503");
        assertThat(sender.attempts).isEqualTo(3);
    }

    @Test
    void nonRetryableFailureIsNotRetried() {
        FakeSender sender = new FakeSender(true, new AlertDeliveryException("Telegram responded with HTTP 401", false));

        Alert alert = notifyWith(sender);

        assertThat(alert.getStatus()).isEqualTo(AlertStatus.FAILED);
        assertThat(sender.attempts).isEqualTo(1);
    }

    @Test
    void circuitBreakerOpensAfterRepeatedFailuresAndStopsCallingTheChannel() {
        FakeSender sender = new FakeSender(true);
        sender.alwaysFail = new AlertDeliveryException("Telegram responded with HTTP 401", false);
        AlertService service = service(sender);

        for (int i = 0; i < 5; i++) {
            service.onAlertRequested(new IncidentAlertRequested(1L, AlertTrigger.OPENED, "client:monitor-service"));
        }
        int attemptsWhenOpen = sender.attempts;
        service.onAlertRequested(new IncidentAlertRequested(1L, AlertTrigger.OPENED, "client:monitor-service"));

        assertThat(sender.attempts).isEqualTo(attemptsWhenOpen);
        ArgumentCaptor<Alert> saved = ArgumentCaptor.forClass(Alert.class);
        verify(alerts, org.mockito.Mockito.times(6)).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(AlertStatus.FAILED);
        assertThat(saved.getValue().getDetail()).contains("Circuit breaker");
    }

    @Test
    void resolvedMessageNamesTheActorAndDuration() {
        Incident incident = Incident.open(7L, "demo-nginx", IncidentSource.MONITOR, IncidentType.ASSET_DOWN,
                Severity.HIGH, "Asset demo-nginx is DOWN", null, NOW);
        incident.resolve(NOW.plusSeconds(200));

        String text = AlertMessageFormatter.format(incident, AlertTrigger.RESOLVED, "analyst");

        assertThat(text).contains("RESOLVED: Asset demo-nginx is DOWN").contains("Open for 3m 20s")
                .contains("resolved by analyst");
        assertThat(AlertMessageFormatter.humanize(java.time.Duration.ofSeconds(59))).isEqualTo("59s");
        assertThat(AlertMessageFormatter.humanize(java.time.Duration.ofSeconds(3_700))).isEqualTo("1h 1m");
    }

    private Alert notifyWith(FakeSender sender) {
        service(sender).onAlertRequested(new IncidentAlertRequested(1L, AlertTrigger.OPENED, "client:monitor-service"));
        ArgumentCaptor<Alert> saved = ArgumentCaptor.forClass(Alert.class);
        verify(alerts).save(saved.capture());
        return saved.getValue();
    }

    private AlertService service(AlertSender sender) {
        return new AlertService(List.of(sender), incidents, alerts,
                TelegramAlertSenderTest.properties("http://localhost:1", "token", "chat"),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static final class FakeSender implements AlertSender {

        private final boolean configured;
        private final Deque<AlertDeliveryException> failures = new ArrayDeque<>();
        private AlertDeliveryException alwaysFail;
        private int attempts;
        private String lastText;

        FakeSender(boolean configured, AlertDeliveryException... failures) {
            this.configured = configured;
            this.failures.addAll(List.of(failures));
        }

        @Override
        public AlertChannel channel() {
            return AlertChannel.TELEGRAM;
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public void send(String text) {
            attempts++;
            lastText = text;
            if (alwaysFail != null) {
                throw alwaysFail;
            }
            if (!failures.isEmpty()) {
                throw failures.pop();
            }
        }
    }
}
