package com.straja.incident.api;

import com.straja.common.api.PageResponse;
import com.straja.incident.api.dto.AlertResponse;
import com.straja.incident.api.dto.CommentRequest;
import com.straja.incident.api.dto.IncidentEventResponse;
import com.straja.incident.api.dto.IncidentResponse;
import com.straja.incident.api.dto.TransitionRequest;
import com.straja.incident.domain.IncidentStatus;
import com.straja.incident.domain.IncidentType;
import com.straja.incident.domain.Severity;
import com.straja.incident.service.IncidentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/incidents")
@Tag(name = "Incidents", description = "Incident triage: list, acknowledge, resolve, comment, audit log")
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "List incidents, newest first", description = "All filters are optional.")
    public PageResponse<IncidentResponse> list(
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(required = false) Severity severity,
            @RequestParam(required = false) IncidentType type,
            @RequestParam(required = false) Long assetId,
            @ParameterObject @PageableDefault(size = 20, sort = "openedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(incidentService.search(status, severity, type, assetId, pageable), IncidentResponse::from);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Get an incident")
    public IncidentResponse get(@PathVariable Long id) {
        return IncidentResponse.from(incidentService.get(id));
    }

    @PostMapping("/{id}/ack")
    @PreAuthorize("hasRole('ANALYST')")
    @Operation(summary = "Acknowledge an OPEN incident", description = "409 if it is not OPEN.")
    public IncidentResponse acknowledge(@PathVariable Long id,
                                        @Valid @RequestBody(required = false) TransitionRequest request) {
        return IncidentResponse.from(incidentService.acknowledge(id, commentOf(request)));
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('ANALYST')")
    @Operation(summary = "Resolve an OPEN or ACKNOWLEDGED incident", description = "409 if it is already RESOLVED.")
    public IncidentResponse resolve(@PathVariable Long id,
                                    @Valid @RequestBody(required = false) TransitionRequest request) {
        return IncidentResponse.from(incidentService.resolve(id, commentOf(request)));
    }

    @PostMapping("/{id}/comments")
    @PreAuthorize("hasRole('ANALYST')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a comment to the incident's audit log")
    public IncidentEventResponse comment(@PathVariable Long id, @Valid @RequestBody CommentRequest request) {
        return IncidentEventResponse.from(incidentService.comment(id, request.comment()));
    }

    @GetMapping("/{id}/events")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Audit log of an incident, oldest first")
    public PageResponse<IncidentEventResponse> events(@PathVariable Long id,
            @ParameterObject @PageableDefault(size = 50, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return PageResponse.of(incidentService.events(id, pageable), IncidentEventResponse::from);
    }

    @GetMapping("/{id}/alerts")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Notifications sent (or skipped) for an incident")
    public PageResponse<AlertResponse> alerts(@PathVariable Long id,
            @ParameterObject @PageableDefault(size = 50, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return PageResponse.of(incidentService.alerts(id, pageable), AlertResponse::from);
    }

    private static String commentOf(TransitionRequest request) {
        return request == null || request.comment() == null || request.comment().isBlank() ? null : request.comment();
    }
}
