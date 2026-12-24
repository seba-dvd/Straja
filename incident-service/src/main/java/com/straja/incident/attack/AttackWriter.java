package com.straja.incident.attack;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.straja.incident.attack.dto.IngestResponse;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores events and judges them in one transaction. If anything fails nothing is stored, the sender sends the
 * batch again, and no event is ever stored without having been judged. Callers retry lost races.
 */
@Component
public class AttackWriter {

    private static final int MAX_EVIDENCE = 300;

    private final AttackStore store;
    private final RuleBook rules;
    private final AttackIncidents incidents;
    private final AttackProperties properties;
    private final Clock clock;

    public AttackWriter(AttackStore store, RuleBook rules, AttackIncidents incidents, AttackProperties properties,
                        Clock clock) {
        this.store = store;
        this.rules = rules;
        this.incidents = incidents;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public IngestResponse ingest(AttackSource source, List<AttackEvent> events) {
        int stored = store(source, events);
        return new IngestResponse(stored, events.size() - stored);
    }

    /** Replaces the practice data. The profiles are made up too, because practice addresses belong to nobody. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void replacePractice(List<AttackEvent> events, List<AttackerProfile> profiles) {
        removePractice();
        store(AttackSource.SIMULATION, events);
        profiles.forEach(profile -> applyProfile(AttackSource.SIMULATION, profile));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removePractice() {
        store.deletePractice();
        incidents.closePractice();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void saveProfile(AttackerProfile profile) {
        applyProfile(AttackSource.HONEYPOT, profile);
    }

    private int store(AttackSource source, List<AttackEvent> events) {
        Instant now = clock.instant();
        Instant oldest = now.minus(properties.retention());
        List<AttackEvent> usable = events.stream().filter(event -> event.occurredAt().isAfter(oldest))
                // A sensor with a fast clock must not put events into the future, where no window would find them.
                .map(event -> event.occurredAt().isAfter(now) ? event.at(now) : event).toList();
        if (usable.isEmpty()) {
            return 0;
        }
        List<AttackEvent> stored = store.insertNew(source, usable);
        // Sorted by address: concurrent batches then take their row locks in the same order.
        Map<String, List<AttackEvent>> byAttacker = stored.stream()
                .collect(Collectors.groupingBy(AttackEvent::srcIp, TreeMap::new, Collectors.toList()));
        Instant stale = now.minus(properties.enrichment().refreshAfter());
        byAttacker.keySet().forEach(ip -> store.noticeAttacker(source, ip, now, stale));
        byAttacker.forEach((ip, fresh) -> judge(source, ip, fresh));
        return stored.size();
    }

    private void judge(AttackSource source, String ip, List<AttackEvent> fresh) {
        List<Rule> relevant = rules.current().rules().stream()
                .filter(rule -> !rule.isReputationRule() && fresh.stream().anyMatch(rule::matches)).toList();
        if (relevant.isEmpty()) {
            return;
        }
        Instant first = fresh.stream().map(AttackEvent::occurredAt).min(Comparator.naturalOrder()).orElseThrow();
        // Events can arrive late, so a window may also end after the newest fresh event.
        Duration reach = relevant.stream().map(Rule::within).max(Comparator.naturalOrder()).orElseThrow();
        Instant last = fresh.stream().map(AttackEvent::occurredAt).max(Comparator.naturalOrder()).orElseThrow();
        List<AttackEvent> history = store.history(source, ip, first.minus(reach), last.plus(reach));
        for (Rule rule : relevant) {
            RuleEvaluator.evaluate(rule, history, first)
                    .ifPresent(match -> incidents.raise(rule, source, ip, evidence(rule, match, fresh)));
        }
    }

    private void applyProfile(AttackSource source, AttackerProfile profile) {
        store.saveProfile(source, profile, clock.instant());
        if (profile.riskScore() == null) {
            return;
        }
        rules.current().rules().stream()
                .filter(rule -> rule.isReputationRule() && profile.riskScore() >= rule.riskAtLeast())
                .forEach(rule -> incidents.raise(rule, source, profile.ip(),
                        "Risk score " + profile.riskScore() + " out of 100"));
    }

    private static String evidence(Rule rule, RuleEvaluator.Match match, List<AttackEvent> fresh) {
        if (rule.count() == 1) {
            AttackEvent event = fresh.stream().filter(rule::matches).findFirst().orElseThrow();
            String detail = event.command() != null ? "Command: " + event.command()
                    : event.username() != null ? "Username: " + event.username() : "Seen at " + event.occurredAt();
            return detail.length() > MAX_EVIDENCE ? detail.substring(0, MAX_EVIDENCE) + "…" : detail;
        }
        String what = rule.distinct() == null ? "times" : "different " + rule.distinct().name().toLowerCase() + "s";
        return match.count() + " " + what + " within " + (rule.within().toSeconds() < 60
                ? rule.within().toSeconds() + " seconds" : rule.within().toMinutes() + " minutes");
    }
}
