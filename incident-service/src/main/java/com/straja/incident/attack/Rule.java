package com.straja.incident.attack;

import java.time.Duration;
import java.util.List;

import com.straja.incident.domain.Severity;

/**
 * A detection rule. It looks at one attacker (source address) at a time and is one of two kinds:
 * an event rule ({@code event} set) or a reputation rule ({@code riskAtLeast} set).
 *
 * @param count           matching events needed; with {@code distinct}, different values needed
 * @param within          the time window they must fall into
 * @param distinct        count different values of this field instead of events
 * @param commandContains any of these texts, ignoring case; empty means every command
 */
public record Rule(String id, String title, String description, String mitre, Severity severity, boolean sendsMessage,
                   AttackEventType event, int count, Duration within, Field distinct, List<String> commandContains,
                   Integer riskAtLeast) {

    public enum Field { USERNAME, PASSWORD }

    boolean isReputationRule() {
        return riskAtLeast != null;
    }

    boolean matches(AttackEvent candidate) {
        if (candidate.type() != event) {
            return false;
        }
        if (commandContains.isEmpty()) {
            return true;
        }
        String command = candidate.command() == null ? "" : candidate.command().toLowerCase(java.util.Locale.ROOT);
        return commandContains.stream().anyMatch(command::contains);
    }

    String valueOf(AttackEvent candidate) {
        return switch (distinct) {
            case USERNAME -> candidate.username();
            case PASSWORD -> candidate.password();
        };
    }
}
