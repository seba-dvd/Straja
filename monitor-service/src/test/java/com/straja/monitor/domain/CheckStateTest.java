package com.straja.monitor.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class CheckStateTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void failingOnlyAfterThresholdConsecutiveFailures() {
        Check check = check(3);

        check.recordOutcome(CheckStatus.DOWN, NOW);
        check.recordOutcome(CheckStatus.DOWN, NOW);
        assertThat(check.isFailing()).isFalse();

        check.recordOutcome(CheckStatus.DOWN, NOW);
        assertThat(check.isFailing()).isTrue();
        assertThat(check.getConsecutiveFailures()).isEqualTo(3);
    }

    @Test
    void successOrDegradedResetsTheStreak() {
        Check check = check(2);
        check.recordOutcome(CheckStatus.DOWN, NOW);
        check.recordOutcome(CheckStatus.DEGRADED, NOW);
        check.recordOutcome(CheckStatus.DOWN, NOW);

        assertThat(check.isFailing()).isFalse();
        assertThat(check.getConsecutiveFailures()).isEqualTo(1);
    }

    @Test
    void outcomeSchedulesNextRunAfterInterval() {
        Check check = check(1);
        check.recordOutcome(CheckStatus.UP, NOW);

        assertThat(check.getNextRunAt()).isEqualTo(NOW.plusSeconds(30));
        assertThat(check.getLastCheckedAt()).isEqualTo(NOW);
    }

    @Test
    void skipKeepsStatusAndStreak() {
        Check check = check(3);
        check.recordOutcome(CheckStatus.DOWN, NOW);
        check.skip(NOW.plusSeconds(100));

        assertThat(check.getConsecutiveFailures()).isEqualTo(1);
        assertThat(check.getCurrentStatus()).isEqualTo(CheckStatus.DOWN);
        assertThat(check.getNextRunAt()).isEqualTo(NOW.plusSeconds(130));
    }

    @Test
    void reconfigureResetsStreak() {
        Check check = check(1);
        check.recordOutcome(CheckStatus.DOWN, NOW);
        check.reconfigure(spec(1, true), NOW);

        assertThat(check.isFailing()).isFalse();
    }

    @Test
    void overallStatus() {
        Check up = check(3);
        up.recordOutcome(CheckStatus.UP, NOW);
        Check oneFailure = check(3);
        oneFailure.recordOutcome(CheckStatus.DOWN, NOW);
        Check failing = check(1);
        failing.recordOutcome(CheckStatus.DOWN, NOW);
        Check disabledFailing = new Check(1L, spec(1, false), NOW);
        disabledFailing.recordOutcome(CheckStatus.DOWN, NOW);

        assertThat(OverallStatus.of(List.of())).isEqualTo(OverallStatus.UNKNOWN);
        assertThat(OverallStatus.of(List.of(check(3)))).isEqualTo(OverallStatus.UNKNOWN);
        assertThat(OverallStatus.of(List.of(up))).isEqualTo(OverallStatus.UP);
        assertThat(OverallStatus.of(List.of(up, oneFailure))).isEqualTo(OverallStatus.DEGRADED);
        assertThat(OverallStatus.of(List.of(up, oneFailure, failing))).isEqualTo(OverallStatus.DOWN);
        assertThat(OverallStatus.of(List.of(up, disabledFailing))).isEqualTo(OverallStatus.UP);
    }

    @Test
    void uptimePercent() {
        assertThat(Uptime.percent(0, 0)).isNull();
        assertThat(Uptime.percent(10, 0)).isEqualTo(100.0);
        assertThat(Uptime.percent(3, 1)).isEqualTo(66.67);
        assertThat(Uptime.percent(4, 4)).isEqualTo(0.0);
    }

    private static Check check(int threshold) {
        return new Check(1L, spec(threshold, true), NOW);
    }

    private static CheckSpec spec(int threshold, boolean enabled) {
        return new CheckSpec(CheckType.TCP, 22, null, false, 30, 2000, threshold, enabled);
    }
}
