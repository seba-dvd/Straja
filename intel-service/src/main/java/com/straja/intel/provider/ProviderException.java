package com.straja.intel.provider;

/** A failed provider call. The message is shown to users, so it never contains a URL, header or key. */
public class ProviderException extends RuntimeException {

    private final boolean retryable;

    public ProviderException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
