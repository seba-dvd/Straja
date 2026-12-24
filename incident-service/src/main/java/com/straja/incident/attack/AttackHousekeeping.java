package com.straja.incident.attack;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Closes attack incidents that went quiet and deletes old events. */
@Component
public class AttackHousekeeping {

    private static final Logger log = LoggerFactory.getLogger(AttackHousekeeping.class);

    private final AttackIncidents incidents;
    private final AttackStore store;
    private final AttackProperties properties;
    private final Clock clock;

    public AttackHousekeeping(AttackIncidents incidents, AttackStore store, AttackProperties properties, Clock clock) {
        this.incidents = incidents;
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT2M")
    public void run() {
        int closed = incidents.closeQuiet();
        int purged = store.purgeOlderThan(clock.instant().minus(properties.retention()));
        if (closed > 0 || purged > 0) {
            log.info("Closed {} quiet attack incidents, deleted {} old events", closed, purged);
        }
    }
}
