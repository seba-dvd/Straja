package com.straja.incident.attack.dto;

import java.time.Instant;

import com.straja.incident.attack.AttackEventType;
import io.swagger.v3.oas.annotations.media.Schema;

public record EventView(
        long id,
        AttackEventType type,
        String srcIp,
        String username,
        String password,
        @Schema(description = "The command typed, or the URL of a FILE_DOWNLOAD") String command,
        String sessionId,
        Instant occurredAt) {
}
