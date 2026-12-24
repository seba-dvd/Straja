package com.straja.incident.service;

import com.straja.common.security.ActorResolver;
import com.straja.incident.api.dto.SignalRequest;
import com.straja.incident.api.dto.SignalResponse;
import org.springframework.stereotype.Service;

/** Entry point for signals. */
@Service
public class SignalService {

    private final IncidentWriter writer;

    public SignalService(IncidentWriter writer) {
        this.writer = writer;
    }

    public SignalResponse handle(SignalRequest signal) {
        String actor = ActorResolver.currentActor();
        return ConflictRetry.run(() -> writer.apply(signal, actor));
    }
}
