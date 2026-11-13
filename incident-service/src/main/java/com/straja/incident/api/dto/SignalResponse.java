package com.straja.incident.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record SignalResponse(
        @Schema(description = "The affected incident, or null when the signal was ignored") Long incidentId,
        Action action) {

    public enum Action {
        /** A new incident was opened. */
        OPENED,
        /** An open incident already existed; its occurrence count was incremented. */
        DEDUPLICATED,
        /** The open incident was auto-resolved. */
        RESOLVED,
        /** Nothing to do (e.g. RECOVERED without an open incident). */
        IGNORED
    }
}
