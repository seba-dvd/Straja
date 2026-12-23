package com.straja.incident.attack;

import java.time.Clock;
import java.time.Duration;

import com.straja.common.client.MachineRestClient;
import com.straja.incident.service.ConflictRetry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Asks intel-service about new attackers, a few at a time and never while events are coming in: a slow or broken
 * provider must not hold up the honeypot. Addresses wait in the database, so a restart loses nothing.
 */
@Service
public class AttackerLookup {

    private static final Logger log = LoggerFactory.getLogger(AttackerLookup.class);

    private static final Duration FIRST_RETRY = Duration.ofMinutes(5);
    private static final Duration LAST_RETRY = Duration.ofHours(6);

    /** The part of the intel-service answer that is used. */
    record Answer(String countryCode, String asn, String networkOwner, Integer riskScore) {
    }

    private final AttackStore store;
    private final AttackWriter writer;
    private final AttackProperties.Enrichment properties;
    private final RestClient client;
    private final Clock clock;

    public AttackerLookup(AttackStore store, AttackWriter writer, AttackProperties properties,
                          ClientRegistrationRepository registrations, OAuth2AuthorizedClientService authorizedClients,
                          Clock clock) {
        this.store = store;
        this.writer = writer;
        this.properties = properties.enrichment();
        this.client = MachineRestClient.create(registrations, authorizedClients,
                AttackProperties.Enrichment.CLIENT_REGISTRATION_ID, this.properties.intelServiceUrl(),
                this.properties.connectTimeout(), this.properties.readTimeout());
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${straja.attacks.enrichment.interval:30s}",
            initialDelayString = "${straja.attacks.enrichment.interval:30s}")
    public void run() {
        if (!properties.enabled()) {
            return;
        }
        for (AttackStore.Pending pending : store.dueForLookup(clock.instant(), properties.perRun())) {
            if (!lookUp(pending)) {
                return;
            }
        }
    }

    /** @return false when intel-service itself is in trouble, so asking about the next address is pointless */
    private boolean lookUp(AttackStore.Pending pending) {
        AttackerProfile profile;
        try {
            Answer answer = client.get().uri("/internal/intel/ip/{ip}", pending.ip()).retrieve().body(Answer.class);
            profile = answer == null ? empty(pending)
                    : new AttackerProfile(pending.ip(), answer.countryCode(), answer.asn(), answer.networkOwner(), answer.riskScore());
        } catch (HttpClientErrorException.UnprocessableContent e) {
            // A private or reserved address: no provider will ever know it.
            save(empty(pending));
            return true;
        } catch (RestClientException | OAuth2AuthorizationException e) {
            log.warn("Looking up an attacker failed ({}); trying again later", e.getClass().getSimpleName());
            postpone(pending);
            return false;
        }
        if (profile.isEmpty()) {
            postpone(pending);
        } else {
            save(profile);
        }
        return true;
    }

    private static AttackerProfile empty(AttackStore.Pending pending) {
        return new AttackerProfile(pending.ip(), null, null, null, null);
    }

    private void save(AttackerProfile profile) {
        ConflictRetry.run(() -> {
            writer.saveProfile(profile);
            return null;
        });
    }

    private void postpone(AttackStore.Pending pending) {
        Duration wait = FIRST_RETRY.multipliedBy(1L << Math.min(pending.attempts(), 10));
        store.postponeLookup(pending.ip(), clock.instant().plus(wait.compareTo(LAST_RETRY) > 0 ? LAST_RETRY : wait));
    }
}
