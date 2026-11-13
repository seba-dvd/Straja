package com.straja.monitor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import com.straja.monitor.check.CheckOutcome;
import com.straja.monitor.config.MonitorProperties;
import com.straja.monitor.domain.Check;
import com.straja.monitor.domain.CheckResult;
import com.straja.monitor.repository.CheckRepository;
import com.straja.monitor.repository.CheckResultRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists what the scheduler observed. Each method is one short transaction. */
@Service
public class CheckRunService {

    private static final Logger log = LoggerFactory.getLogger(CheckRunService.class);

    private final CheckRepository checks;
    private final CheckResultRepository results;
    private final MonitorProperties properties;
    private final Clock clock;

    public CheckRunService(CheckRepository checks, CheckResultRepository results, MonitorProperties properties,
                           Clock clock) {
        this.checks = checks;
        this.results = results;
        this.properties = properties;
        this.clock = clock;
    }

    /** Stores the result and updates the check's streak and next run. Empty if the check was deleted meanwhile. */
    @Transactional
    public Optional<Check> record(Long checkId, CheckOutcome outcome) {
        return checks.findById(checkId).map(check -> {
            Instant now = clock.instant();
            results.save(new CheckResult(checkId, outcome.status(), outcome.latencyMs(), outcome.message(), now));
            check.recordOutcome(outcome.status(), now);
            return check;
        });
    }

    /** A run that did not happen (disabled asset, host no longer allowed): push the next run forward, keep the streak. */
    @Transactional
    public void reschedule(Long checkId) {
        checks.findById(checkId).ifPresent(check -> check.skip(clock.instant()));
    }

    @Transactional
    public int purgeOldResults() {
        Instant cutoff = clock.instant().minus(properties.resultsRetention());
        int deleted = results.deleteOlderThan(cutoff);
        if (deleted > 0) {
            log.info("Purged {} check results older than {}", deleted, cutoff);
        }
        return deleted;
    }
}
