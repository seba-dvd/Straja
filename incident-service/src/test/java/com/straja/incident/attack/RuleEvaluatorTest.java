package com.straja.incident.attack;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import com.straja.incident.domain.Severity;
import org.junit.jupiter.api.Test;

class RuleEvaluatorTest {

    private static final Instant T0 = Instant.parse("2026-12-24T00:00:00Z");

    @Test
    void thresholdIsReachedOnlyInsideTheWindow() {
        Rule rule = rule(AttackEventType.LOGIN_FAILED, 3, Duration.ofMinutes(5), null);

        assertThat(RuleEvaluator.evaluate(rule, logins(0, 60, 300), T0)).get()
                .isEqualTo(new RuleEvaluator.Match(3, T0.plusSeconds(300)));
        assertThat(RuleEvaluator.evaluate(rule, logins(0, 60, 301), T0)).isEmpty();
        assertThat(RuleEvaluator.evaluate(rule, logins(0, 60), T0)).isEmpty();
        // The first login has left the window, the next three have not.
        assertThat(RuleEvaluator.evaluate(rule, logins(0, 400, 500, 600), T0)).isPresent();
    }

    @Test
    void windowsThatEndedBeforeTheNewEventsAreNotJudgedAgain() {
        Rule rule = rule(AttackEventType.LOGIN_FAILED, 3, Duration.ofMinutes(5), null);

        assertThat(RuleEvaluator.evaluate(rule, logins(0, 1, 2, 3000), T0.plusSeconds(3000))).isEmpty();
        assertThat(RuleEvaluator.evaluate(rule, logins(0, 1, 2, 3), T0.plusSeconds(3))).isPresent();
    }

    @Test
    void distinctCountsValuesAndForgetsThoseThatLeftTheWindow() {
        Rule rule = rule(AttackEventType.LOGIN_FAILED, 3, Duration.ofMinutes(1), Rule.Field.USERNAME);

        assertThat(RuleEvaluator.evaluate(rule, List.of(login(0, "a"), login(1, "b"), login(2, "a"), login(3, "b")), T0))
                .isEmpty();
        assertThat(RuleEvaluator.evaluate(rule, List.of(login(0, "a"), login(1, "b"), login(2, "c")), T0)).isPresent();
        assertThat(RuleEvaluator.evaluate(rule, List.of(login(0, "a"), login(50, "b"), login(61, "c")), T0)).isEmpty();
        // "a" was seen twice, so it still counts after its first event has left.
        assertThat(RuleEvaluator.evaluate(rule, List.of(login(0, "a"), login(30, "a"), login(50, "b"), login(61, "c")), T0))
                .isPresent();
        assertThat(RuleEvaluator.evaluate(rule, List.of(login(0, null), login(1, null), login(2, null)), T0)).isEmpty();
    }

    @Test
    void commandTextIsComparedWithoutCase() {
        Rule rule = new Rule("r", "t", "d", "T1105", Severity.HIGH, true, AttackEventType.COMMAND, 1, Duration.ZERO,
                null, List.of("wget "), null);

        assertThat(rule.matches(command("cd /tmp; WGET http://x"))).isTrue();
        assertThat(rule.matches(command("ls"))).isFalse();
        assertThat(rule.matches(command(null))).isFalse();
        assertThat(rule.matches(login(0, "wget "))).isFalse();
    }

    @Test
    void attackerTextIsCutWithoutBreakingAnEmoji() {
        String text = "x".repeat(AttackEvent.MAX_CREDENTIAL - 1) + "😀";

        assertThat(login(0, text).username()).isEqualTo("x".repeat(AttackEvent.MAX_CREDENTIAL - 1));
        assertThat(login(0, "😀").username()).isEqualTo("😀");
    }

    private static Rule rule(AttackEventType event, int count, Duration within, Rule.Field distinct) {
        return new Rule("r", "t", "d", "T1110", Severity.MEDIUM, false, event, count, within, distinct, List.of(), null);
    }

    private static List<AttackEvent> logins(int... seconds) {
        return IntStream.of(seconds).mapToObj(second -> login(second, "root")).toList();
    }

    private static AttackEvent login(int second, String username) {
        return new AttackEvent("k" + second, AttackEventType.LOGIN_FAILED, "203.0.113.5", username, "x", null, null, null,
                T0.plusSeconds(second));
    }

    private static AttackEvent command(String text) {
        return new AttackEvent("k", AttackEventType.COMMAND, "203.0.113.5", null, null, text, null, null, T0);
    }
}
