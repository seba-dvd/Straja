package com.straja.intel.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class RiskScoreTest {

    @Test
    void isTheWeightedAverageAndExplainsEveryShare() {
        RiskScore score = RiskScore.of(List.of(
                scored(IntelSource.ABUSEIPDB, 90, 60), scored(IntelSource.VIRUSTOTAL, 40, 40), location()));

        assertThat(score.value()).isEqualTo(70);
        assertThat(score.sources()).extracting(SourceResult::contribution).containsExactly(54.0, 16.0, null);
    }

    @Test
    void aMissingProviderDoesNotPullTheScoreDown() {
        RiskScore score = RiskScore.of(List.of(scored(IntelSource.ABUSEIPDB, 90, 60),
                new SourceResult(IntelSource.VIRUSTOTAL, SourceStatus.FAILED, null, 40, null, "")));

        assertThat(score.value()).isEqualTo(90);
    }

    @Test
    void isUnknownRatherThanZeroWhenNobodyScored() {
        RiskScore score = RiskScore.of(List.of(location()));

        assertThat(score.value()).isNull();
        assertThat(RiskLevel.of(score.value())).isEqualTo(RiskLevel.UNKNOWN);
    }

    @Test
    void levelsStartAt25And75() {
        assertThat(List.of(0, 24, 25, 74, 75, 100)).extracting(RiskLevel::of).containsExactly(
                RiskLevel.LOW, RiskLevel.LOW, RiskLevel.MEDIUM, RiskLevel.MEDIUM, RiskLevel.HIGH, RiskLevel.HIGH);
    }

    private static SourceResult scored(IntelSource source, int score, int weight) {
        return new SourceResult(source, SourceStatus.OK, score, weight, null, "");
    }

    private static SourceResult location() {
        return new SourceResult(IntelSource.GEOLITE, SourceStatus.OK, null, 0, null, "");
    }
}
