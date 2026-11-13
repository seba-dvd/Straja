package com.straja.incident.alert;

/**
 * A notification could not be delivered. The message is safe to store and log:
 * it never contains URLs, tokens or response bodies.
 */
public class AlertDeliveryException extends RuntimeException {

    private final boolean retryable;

    public AlertDeliveryException(String safeMessage, boolean retryable) {
        super(safeMessage);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
