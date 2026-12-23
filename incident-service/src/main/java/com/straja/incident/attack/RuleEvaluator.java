package com.straja.incident.attack;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Decides whether an event rule is met. Pure logic: the caller loads the events of one attacker. */
final class RuleEvaluator {

    private RuleEvaluator() {
    }

    /** The first moment a window reached the rule's count, and how much was in it. */
    record Match(int count, Instant at) {
    }

    /**
     * @param events one attacker's events, oldest first, reaching back at least one window before {@code since}
     * @param since  only windows that end at or after this moment count: older ones were judged already
     */
    static Optional<Match> evaluate(Rule rule, List<AttackEvent> events, Instant since) {
        List<AttackEvent> matching = events.stream().filter(rule::matches).toList();
        Map<String, Integer> values = new HashMap<>();
        int start = 0;
        for (int end = 0; end < matching.size(); end++) {
            AttackEvent newest = matching.get(end);
            if (rule.distinct() != null && rule.valueOf(newest) != null) {
                values.merge(rule.valueOf(newest), 1, Integer::sum);
            }
            while (matching.get(start).occurredAt().isBefore(newest.occurredAt().minus(rule.within()))) {
                AttackEvent expired = matching.get(start++);
                if (rule.distinct() != null && rule.valueOf(expired) != null) {
                    values.computeIfPresent(rule.valueOf(expired), (value, seen) -> seen == 1 ? null : seen - 1);
                }
            }
            int count = rule.distinct() == null ? end - start + 1 : values.size();
            if (count >= rule.count() && !newest.occurredAt().isBefore(since)) {
                return Optional.of(new Match(count, newest.occurredAt()));
            }
        }
        return Optional.empty();
    }
}
