package com.straja.incident.attack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RuleFilesTest {

    private static final String VALID = """
            id: many-logins
            title: Many logins
            description: Text
            mitre: T1110.001
            severity: medium
            notify: false
            when:
              event: login_failed
              count: 10
              within: 5m
            """;

    @TempDir
    Path directory;

    @Test
    void readsAThresholdRule() {
        Rule rule = RuleParser.parse(VALID);

        assertThat(rule.event()).isEqualTo(AttackEventType.LOGIN_FAILED);
        assertThat(rule.count()).isEqualTo(10);
        assertThat(rule.within()).isEqualTo(Duration.ofMinutes(5));
        assertThat(rule.isReputationRule()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "severity: medium -> severity: huge",
            "event: login_failed -> event: login_fail",
            "count: 10 -> cuont: 10",
            "count: 10 -> count: 0",
            "within: 5m -> within: soon",
            "within: 5m -> within: 25h",
            "mitre: T1110.001 -> mitre: 1110",
            "notify: false -> notify: maybe",
            "id: many-logins -> id: ../x",
            "title: Many logins -> title: !!javax.script.ScriptEngineManager []",
    })
    void refusesAnythingItDoesNotUnderstand(String change) {
        String[] parts = change.split(" -> ");

        assertThatThrownBy(() -> RuleParser.parse(VALID.replace(parts[0], parts[1])))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesACountWithoutAWindow() {
        assertThatThrownBy(() -> RuleParser.parse(VALID.replace("  within: 5m\n", "")))
                .hasMessageContaining("within");
    }

    @Test
    void theRulesInTheRepositoryAreValid() {
        RuleBook book = book(Path.of("../rules"));

        assertThat(book.current().problem()).isNull();
        assertThat(book.current().rules()).extracting(Rule::id).contains("password-guessing", "known-attacker");
    }

    @Test
    void aBrokenFileKeepsTheLastGoodRulesUntilItIsFixed() throws IOException {
        Path file = Files.writeString(directory.resolve("a.yml"), VALID);
        RuleBook book = book(directory);
        assertThat(book.current().rules()).hasSize(1);

        Files.writeString(file, VALID.replace("count: 10", "count: ten"));
        book.reload();
        assertThat(book.current().rules()).hasSize(1);
        assertThat(book.current().problem()).startsWith("a.yml").contains("count");

        Files.writeString(file, VALID.replace("count: 10", "count: 20"));
        Files.writeString(directory.resolve("b.yml"), VALID);
        book.reload();
        assertThat(book.current().problem()).startsWith("b.yml").contains("many-logins");

        Files.delete(directory.resolve("b.yml"));
        book.reload();
        assertThat(book.current().problem()).isNull();
        assertThat(book.current().rules()).extracting(Rule::count).isEqualTo(List.of(20));
    }

    @Test
    void aMissingFolderIsReportedInsteadOfStoppingTheService() {
        assertThat(book(directory.resolve("nope")).current().problem()).contains("cannot be read");
    }

    private static RuleBook book(Path directory) {
        return new RuleBook(new AttackProperties(false, directory, Duration.ofDays(90), Duration.ofHours(24),
                Duration.ofMinutes(5), null));
    }
}
