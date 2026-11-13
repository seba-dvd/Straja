package com.straja.incident.alert;

import com.straja.incident.domain.AlertChannel;

/** One notification channel. TODO(phase2+): email. */
public interface AlertSender {

    AlertChannel channel();

    /** False when the channel has no credentials; alerts are then recorded as SKIPPED. */
    boolean isConfigured();

    /**
     * Delivers the text once (no retries here).
     *
     * @throws AlertDeliveryException when delivery fails
     */
    void send(String text);
}
