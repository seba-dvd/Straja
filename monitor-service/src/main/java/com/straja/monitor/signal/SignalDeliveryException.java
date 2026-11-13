package com.straja.monitor.signal;

/** A signal could not be delivered to incident-service; it will be sent again on a later tick. */
public class SignalDeliveryException extends RuntimeException {

    public SignalDeliveryException(String message) {
        super(message);
    }
}
