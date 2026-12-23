package com.straja.monitor.api;

import java.net.URI;
import java.util.function.Function;

import com.straja.common.api.PageResponse;
import com.straja.monitor.api.dto.AssetRequest;
import com.straja.monitor.api.dto.AssetResponse;
import com.straja.monitor.api.dto.AssetStatusResponse;
import com.straja.monitor.api.dto.CheckRequest;
import com.straja.monitor.api.dto.CheckResponse;
import com.straja.monitor.api.dto.UptimeResponse;
import com.straja.monitor.api.dto.UptimeWindow;
import com.straja.monitor.service.AssetService;
import com.straja.monitor.service.AssetStatusService;
import com.straja.monitor.service.CheckService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assets")
@Tag(name = "Assets", description = "Monitored assets (only hosts on the allowlist)")
public class AssetController {

    private final AssetService assetService;
    private final CheckService checkService;
    private final AssetStatusService statusService;

    public AssetController(AssetService assetService, CheckService checkService, AssetStatusService statusService) {
        this.assetService = assetService;
        this.checkService = checkService;
        this.statusService = statusService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ANALYST')")
    @Operation(summary = "Create an asset", description = "Requires ANALYST. Returns 422 if the host is not allowlisted.")
    public ResponseEntity<AssetResponse> create(@Valid @RequestBody AssetRequest request) {
        AssetResponse body = AssetResponse.from(assetService.create(request));
        return ResponseEntity.created(URI.create("/api/assets/" + body.id())).body(body);
    }

    @GetMapping
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "List assets")
    public PageResponse<AssetResponse> list(
            @ParameterObject @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return PageResponse.of(assetService.list(pageable), AssetResponse::from);
    }

    @GetMapping("/status")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Current status of all assets", description = "The dashboard's status grid in one request.")
    public PageResponse<AssetStatusResponse> statuses(
            @ParameterObject @PageableDefault(size = 50, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return PageResponse.of(statusService.statuses(pageable), Function.identity());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Get an asset")
    public AssetResponse get(@PathVariable Long id) {
        return AssetResponse.from(assetService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ANALYST')")
    @Operation(summary = "Replace an asset")
    public AssetResponse update(@PathVariable Long id, @Valid @RequestBody AssetRequest request) {
        return AssetResponse.from(assetService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete an asset with its checks and results", description = "Requires ADMIN.")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        assetService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/checks")
    @PreAuthorize("hasRole('ANALYST')")
    @Operation(summary = "Add a check to an asset")
    public ResponseEntity<CheckResponse> createCheck(@PathVariable Long id, @Valid @RequestBody CheckRequest request) {
        CheckResponse body = CheckResponse.from(checkService.create(id, request));
        return ResponseEntity.created(URI.create("/api/checks/" + body.id())).body(body);
    }

    @GetMapping("/{id}/checks")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "List the checks of an asset")
    public PageResponse<CheckResponse> listChecks(@PathVariable Long id,
            @ParameterObject @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return PageResponse.of(checkService.listForAsset(id, pageable), CheckResponse::from);
    }

    @GetMapping("/{id}/status")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Current status of an asset and each of its checks",
            description = "DOWN once any check reaches its failure threshold; DEGRADED for slow or not-yet-confirmed failures.")
    public AssetStatusResponse status(@PathVariable Long id) {
        return statusService.status(id);
    }

    @GetMapping("/{id}/uptime")
    @PreAuthorize("hasRole('VIEWER')")
    @Operation(summary = "Uptime percentage of an asset", description = "window: 1h, 24h (default), 7d or 30d.")
    public UptimeResponse uptime(@PathVariable Long id, @RequestParam(defaultValue = "24h") UptimeWindow window) {
        return statusService.uptime(id, window);
    }
}
