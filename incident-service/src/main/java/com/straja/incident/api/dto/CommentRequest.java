package com.straja.incident.api.dto;

import com.straja.incident.domain.IncidentEvent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentRequest(@NotBlank @Size(max = IncidentEvent.MAX_COMMENT_LENGTH) String comment) {
}
