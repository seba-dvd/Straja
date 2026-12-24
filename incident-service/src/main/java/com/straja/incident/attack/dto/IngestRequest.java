package com.straja.incident.attack.dto;

import java.time.Instant;
import java.util.List;

import com.straja.incident.attack.AttackEvent;
import com.straja.incident.attack.AttackEventType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record IngestRequest(@NotEmpty @Size(max = MAX_EVENTS) List<@NotNull @Valid Item> events) {

    public static final int MAX_EVENTS = 500;
    /** Far above what is stored: longer texts are cut, so attackers cannot block a batch with a long password. */
    private static final int MAX_TEXT = 20_000;

    public record Item(
            @Schema(description = "Unique per event; the same key sent again is ignored") @NotBlank @Size(max = 64) String key,
            @NotNull AttackEventType type,
            @Schema(example = "203.0.113.7") @NotBlank @Size(max = 45) String srcIp,
            @Size(max = MAX_TEXT) String username,
            @Size(max = MAX_TEXT) String password,
            @Schema(description = "The command typed, or the URL of a FILE_DOWNLOAD") @Size(max = MAX_TEXT) String command,
            @Size(max = 64) String sessionId,
            @Size(max = 64) String sensor,
            @NotNull Instant occurredAt) {

        public AttackEvent toEvent() {
            return new AttackEvent(key, type, srcIp, username, password, command, sessionId, sensor, occurredAt);
        }
    }
}
