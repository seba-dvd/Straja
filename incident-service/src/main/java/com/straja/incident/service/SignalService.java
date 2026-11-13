package com.straja.incident.service;

import com.straja.common.security.ActorResolver;
import com.straja.incident.api.dto.SignalRequest;
import com.straja.incident.api.dto.SignalResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * Entry point for signals. When two signals for the same problem race, one transaction loses
 * (unique key on the open dedup key, or the optimistic version check). The loser is simply applied again:
 * it then sees the incident the winner created and deduplicates into it.
 */
@Service
public class SignalService {

    private static final Logger log = LoggerFactory.getLogger(SignalService.class);

    static final int MAX_ATTEMPTS = 5;

    private final IncidentWriter writer;

    public SignalService(IncidentWriter writer) {
        this.writer = writer;
    }

    public SignalResponse handle(SignalRequest signal) {
        String actor = ActorResolver.currentActor();
        for (int attempt = 1; ; attempt++) {
            try {
                return writer.apply(signal, actor);
            } catch (DataIntegrityViolationException | OptimisticLockingFailureException
                     | PessimisticLockingFailureException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                log.debug("Signal {} for asset {} raced with another one, retrying (attempt {})", signal.type(),
                        signal.assetId(), attempt);
            }
        }
    }
}
