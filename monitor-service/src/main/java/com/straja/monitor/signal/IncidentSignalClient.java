package com.straja.monitor.signal;

public interface IncidentSignalClient {

    /**
     * Delivers one signal.
     *
     * @throws SignalDeliveryException if incident-service did not accept it
     */
    void send(SignalPayload signal);
}
