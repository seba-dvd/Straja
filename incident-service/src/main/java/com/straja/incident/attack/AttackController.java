package com.straja.incident.attack;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import com.straja.common.api.PageResponse;
import com.straja.incident.attack.AttackStore.Column;
import com.straja.incident.attack.dto.AttackStatusResponse;
import com.straja.incident.attack.dto.AttackSummaryResponse;
import com.straja.incident.attack.dto.AttackWindow;
import com.straja.incident.attack.dto.EventView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/attacks")
@Tag(name = "Attacks", description = "What attackers did in the honeypot, and practice runs")
public class AttackController {

    private static final int TOP = 10;

    private final AttackStore store;
    private final RuleBook rules;
    private final PracticeRun practice;
    private final AttackProperties properties;
    private final Clock clock;

    public AttackController(AttackStore store, RuleBook rules, PracticeRun practice, AttackProperties properties,
                            Clock clock) {
        this.store = store;
        this.rules = rules;
        this.practice = practice;
        this.properties = properties;
        this.clock = clock;
    }

    @GetMapping("/status")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "What is set up, how much data there is, and the detection rules in use")
    public AttackStatusResponse status() {
        AttackStore.SourceSummary honeypot = store.summary(AttackSource.HONEYPOT);
        RuleBook.Loaded loaded = rules.current();
        return new AttackStatusResponse(properties.ingestEnabled(), honeypot.events(), honeypot.lastEventAt(),
                store.summary(AttackSource.SIMULATION).events(), properties.enrichment().enabled(),
                loaded.rules().stream().map(AttackStatusResponse.RuleView::from).toList(), loaded.problem());
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Totals, timeline and top lists for 24h, 7d or 30d")
    public AttackSummaryResponse summary(@RequestParam(defaultValue = "HONEYPOT") AttackSource source,
                                         @RequestParam(defaultValue = "24h") AttackWindow window) {
        Instant to = clock.instant();
        long bucket = window.bucket().toSeconds();
        int buckets = (int) (window.duration().toSeconds() / bucket);
        // Whole buckets (full hours or days), so bars do not change their content on every refresh.
        Instant from = Instant.ofEpochSecond((to.getEpochSecond() / bucket + 1 - buckets) * bucket);
        AttackStore.Totals totals = store.totals(source, from);
        long[] counts = store.timeline(source, from, bucket, buckets);
        List<AttackSummaryResponse.Point> timeline = IntStream.range(0, buckets)
                .mapToObj(i -> new AttackSummaryResponse.Point(from.plusSeconds(i * bucket), counts[i])).toList();
        return new AttackSummaryResponse(from, to, totals.events(), totals.attackers(), totals.loginsTried(),
                totals.loginsSucceeded(), bucket, timeline, store.topAttackers(source, from, TOP),
                store.topCountries(source, from, TOP), store.topValues(source, Column.USERNAME, from, TOP),
                store.topValues(source, Column.PASSWORD, from, TOP), store.topValues(source, Column.COMMAND, from, TOP));
    }

    @GetMapping("/events")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Single events, newest first", description = "Sorting is fixed.")
    public PageResponse<EventView> events(@RequestParam(defaultValue = "HONEYPOT") AttackSource source,
                                          @RequestParam(required = false) String ip,
                                          @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        String address = ip == null || ip.isBlank() ? null : SourceIp.normalize(ip);
        return PageResponse.of(store.events(source, address, pageable), event -> event);
    }

    @PostMapping("/practice")
    @PreAuthorize("hasRole('ANALYST')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Play a made-up attack",
            description = "Goes through the same rules, incidents and messages as a real one. Replaces earlier practice data.")
    public void startPractice() {
        practice.start();
    }

    @DeleteMapping("/practice")
    @PreAuthorize("hasRole('ANALYST')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove the practice data and close its incidents")
    public void removePractice() {
        practice.remove();
    }
}
