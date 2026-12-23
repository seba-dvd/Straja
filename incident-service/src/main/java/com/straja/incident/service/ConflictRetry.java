package com.straja.incident.service;

import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;

/**
 * Runs a transaction again when it lost a race. When two reports of the same problem arrive together, one
 * transaction loses (unique key on the open dedup key, or a version check). Applied again, it sees the incident the
 * winner created and is added to it. The action must open its own transaction.
 */
public final class ConflictRetry {

    private static final Logger log = LoggerFactory.getLogger(ConflictRetry.class);

    static final int MAX_ATTEMPTS = 5;

    private ConflictRetry() {
    }

    public static <T> T run(Supplier<T> transaction) {
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.get();
            } catch (DataIntegrityViolationException | OptimisticLockingFailureException
                     | PessimisticLockingFailureException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                log.debug("Lost a race, retrying (attempt {})", attempt);
            }
        }
    }
}
