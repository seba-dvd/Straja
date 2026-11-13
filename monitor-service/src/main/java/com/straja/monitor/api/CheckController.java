package com.straja.monitor.api;

import com.straja.monitor.api.dto.CheckRequest;
import com.straja.monitor.api.dto.CheckResponse;
import com.straja.monitor.service.CheckService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checks")
@Tag(name = "Checks", description = "TCP, HTTP and TLS-expiry checks")
public class CheckController {

    private final CheckService checkService;

    public CheckController(CheckService checkService) {
        this.checkService = checkService;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Get a check with its current state")
    public CheckResponse get(@PathVariable Long id) {
        return CheckResponse.from(checkService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ANALYST')")
    @Operation(summary = "Replace a check's configuration", description = "Resets the failure streak and runs it again soon.")
    public CheckResponse update(@PathVariable Long id, @Valid @RequestBody CheckRequest request) {
        return CheckResponse.from(checkService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a check and its results", description = "Requires ADMIN.")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        checkService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
